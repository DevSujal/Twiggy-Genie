package com.twiggy.genie.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.agent.LlmProperties.ResolvedLlmConfig;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Streaming OpenAI-compatible Chat Completions client supporting:
 * huggingface (router.huggingface.co/v1), gemini, groq, and openrouter.
 */
@Component
@EnableConfigurationProperties(LlmProperties.class)
public class OpenAiCompatibleLlmClient implements LlmClient {

	private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleLlmClient.class);

	private final LlmProperties properties;
	private final ObjectMapper objectMapper;
	private final HttpClient httpClient;

	public OpenAiCompatibleLlmClient(LlmProperties properties, ObjectMapper objectMapper) {
		this.properties = properties;
		this.objectMapper = objectMapper;
		this.httpClient = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(15))
				.build();
	}

	@Override
	public LlmTurnResult streamChat(
			List<Map<String, Object>> messages,
			List<Map<String, Object>> tools,
			Consumer<String> onToken) {
		ResolvedLlmConfig cfg = properties.resolve();
		if (!cfg.hasApiKey()) {
			throw new LlmProviderException(
					"No API key configured for LLM_PROVIDER='" + cfg.provider()
							+ "'. Set the matching env var (HF_TOKEN, GEMINI_API_KEY, GROQ_API_KEY, or OPENROUTER_API_KEY).");
		}

		Map<String, Object> body = new LinkedHashMap<>();
		body.put("model", cfg.model());
		body.put("messages", messages);
		if (tools != null && !tools.isEmpty()) {
			body.put("tools", tools);
			body.put("tool_choice", "auto");
		}
		body.put("stream", true);
		body.put("temperature", 0.2);

		String jsonBody;
		try {
			jsonBody = objectMapper.writeValueAsString(body);
		} catch (Exception ex) {
			throw new LlmProviderException("Failed to serialize LLM request body", ex);
		}

		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(cfg.baseUrl() + "/chat/completions"))
				.timeout(Duration.ofSeconds(Math.max(10, properties.getTimeoutSeconds())))
				.header("Authorization", "Bearer " + cfg.apiKey())
				.header("Content-Type", "application/json")
				.header("Accept", "text/event-stream, application/json")
				.POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
				.build();

		long startNs = System.nanoTime();
		HttpResponse<Stream<String>> response;
		try {
			response = httpClient.send(request, HttpResponse.BodyHandlers.ofLines());
		} catch (IOException ex) {
			long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
			log.error("LLM request failed ({}ms): provider={}, model={}, err={}", durationMs, cfg.provider(), cfg.model(), ex.getMessage());
			throw new LlmProviderException("Failed to reach LLM provider '" + cfg.provider() + "': " + ex.getMessage(), ex);
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new LlmProviderException("LLM request interrupted", ex);
		}

		int status = response.statusCode();
		String contentType = response.headers().firstValue("content-type").orElse("").toLowerCase();
		try (Stream<String> lines = response.body()) {
			if (status >= 400) {
				long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
				String errorText = lines.collect(Collectors.joining("\n"));
				String truncated = errorText.length() > 400 ? errorText.substring(0, 400) + "..." : errorText;
				log.error("LLM HTTP {} ({}ms): provider={}, model={}, body={}", status, durationMs, cfg.provider(), cfg.model(), truncated);
				throw new LlmProviderException("LLM provider '" + cfg.provider() + "' returned HTTP " + status + ": " + truncated);
			}
			LlmTurnResult result = contentType.contains("text/event-stream")
					? parseSseStream(lines, cfg, onToken)
					: parseSingleJson(lines.collect(Collectors.joining("\n")), cfg, onToken);
			long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
			log.info("LLM turn completed ({}ms): provider={}, model={}, toolCalls={}, promptTokens={}, completionTokens={}",
					durationMs, cfg.provider(), cfg.model(), result.toolCalls().size(), result.promptTokens(), result.completionTokens());
			return result;
		}
	}

	LlmTurnResult parseSseStream(Stream<String> lines, ResolvedLlmConfig cfg, Consumer<String> onToken) {
		StringBuilder content = new StringBuilder();
		Map<Integer, ToolCallAccumulator> accumulators = new TreeMap<>();
		int[] usage = new int[2];

		lines.forEach(line -> {
			if (line == null || line.isBlank() || line.startsWith(":")) {
				return;
			}
			if (!line.startsWith("data:")) {
				return;
			}
			String data = line.substring(5).trim();
			if (data.isEmpty() || "[DONE]".equals(data)) {
				return;
			}
			JsonNode root;
			try {
				root = objectMapper.readTree(data);
			} catch (Exception ex) {
				return;
			}
			readUsage(root.path("usage"), usage);

			JsonNode choices = root.path("choices");
			if (!choices.isArray() || choices.isEmpty()) {
				return;
			}
			JsonNode delta = choices.get(0).path("delta");
			if (delta.isMissingNode() || delta.isNull()) {
				return;
			}

			JsonNode contentNode = delta.path("content");
			if (contentNode.isTextual()) {
				String chunk = contentNode.asText();
				if (!chunk.isEmpty()) {
					content.append(chunk);
					if (onToken != null) {
						onToken.accept(chunk);
					}
				}
			}

			JsonNode toolCallsNode = delta.path("tool_calls");
			if (toolCallsNode.isArray()) {
				for (JsonNode tc : toolCallsNode) {
					int index = tc.path("index").asInt(0);
					ToolCallAccumulator acc = accumulators.computeIfAbsent(index, k -> new ToolCallAccumulator());
					if (tc.hasNonNull("id")) {
						String idPart = tc.get("id").asText();
						if (!idPart.isBlank()) {
							acc.id = idPart;
						}
					}
					JsonNode fn = tc.path("function");
					if (fn.hasNonNull("name")) {
						acc.name.append(fn.get("name").asText());
					}
					if (fn.hasNonNull("arguments")) {
						acc.arguments.append(fn.get("arguments").asText());
					}
					if (tc.hasNonNull("extra_content") && tc.get("extra_content").isObject()) {
						@SuppressWarnings("unchecked")
						Map<String, Object> extra = objectMapper.convertValue(tc.get("extra_content"), Map.class);
						acc.extraContent = extra;
					}
				}
			}
		});

		List<ToolCall> toolCalls = accumulators.values().stream()
				.filter(acc -> !acc.name.isEmpty())
				.map(acc -> new ToolCall(
						acc.id != null ? acc.id : "call_" + UUID.randomUUID().toString().substring(0, 8),
						acc.name.toString().trim(),
						acc.arguments.isEmpty() ? "{}" : acc.arguments.toString(),
						acc.extraContent))
				.toList();

		return new LlmTurnResult(content.toString(), toolCalls, cfg.provider(), cfg.model(), usage[0], usage[1]);
	}

	private LlmTurnResult parseSingleJson(String rawJson, ResolvedLlmConfig cfg, Consumer<String> onToken) {
		try {
			JsonNode root = objectMapper.readTree(rawJson);
			int[] usage = new int[2];
			readUsage(root.path("usage"), usage);
			JsonNode message = root.path("choices").path(0).path("message");
			String text = message.path("content").isTextual() ? message.get("content").asText() : "";
			if (!text.isEmpty() && onToken != null) {
				onToken.accept(text);
			}
			List<ToolCall> toolCalls = new ArrayList<>();
			JsonNode tcNode = message.path("tool_calls");
			if (tcNode.isArray()) {
				for (JsonNode tc : tcNode) {
					String id = tc.path("id").asText("call_" + UUID.randomUUID().toString().substring(0, 8));
					String name = tc.path("function").path("name").asText("");
					String args = tc.path("function").path("arguments").asText("{}");
					if (!name.isBlank()) {
						Map<String, Object> extraContent = null;
						if (tc.hasNonNull("extra_content") && tc.get("extra_content").isObject()) {
							@SuppressWarnings("unchecked")
							Map<String, Object> converted = objectMapper.convertValue(tc.get("extra_content"), Map.class);
							extraContent = converted;
						}
						toolCalls.add(new ToolCall(id, name, args, extraContent));
					}
				}
			}
			return new LlmTurnResult(text, toolCalls, cfg.provider(), cfg.model(), usage[0], usage[1]);
		} catch (Exception ex) {
			throw new LlmProviderException("Failed to parse LLM JSON response", ex);
		}
	}

	private static void readUsage(JsonNode usageNode, int[] usage) {
		if (usageNode == null || !usageNode.isObject()) {
			return;
		}
		if (usageNode.has("prompt_tokens")) {
			usage[0] = usageNode.path("prompt_tokens").asInt(usage[0]);
		}
		if (usageNode.has("completion_tokens")) {
			usage[1] = usageNode.path("completion_tokens").asInt(usage[1]);
		}
	}

	private static final class ToolCallAccumulator {
		String id;
		final StringBuilder name = new StringBuilder();
		final StringBuilder arguments = new StringBuilder();
		Map<String, Object> extraContent;
	}
}
