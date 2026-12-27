package com.twiggy.genie.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.agent.LlmClient.LlmTurnResult;
import com.twiggy.genie.agent.LlmProperties.ResolvedLlmConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class OpenAiCompatibleLlmClientTest {

	@Test
	void streamsTokensAndReassemblesChunkedToolCalls() {
		OpenAiCompatibleLlmClient client = new OpenAiCompatibleLlmClient(new LlmProperties(), new ObjectMapper());
		ResolvedLlmConfig cfg = new ResolvedLlmConfig("huggingface", "https://router.huggingface.co/v1", "test-model", "tok");

		Stream<String> sse = Stream.of(
				"data: {\"choices\":[{\"delta\":{\"content\":\"Checking \"}}]}",
				"data: {\"choices\":[{\"delta\":{\"content\":\"menu...\"}}]}",
				"data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_1\",\"extra_content\":{\"google\":{\"thought_signature\":\"sig_abc123\"}},\"function\":{\"name\":\"get_\",\"arguments\":\"{\\\"restaurantId\\\":\"}}]}}]}",
				"data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"name\":\"menu\",\"arguments\":\"\\\"R001\\\"}\"}}]}}]}",
				"data: {\"usage\":{\"prompt_tokens\":120,\"completion_tokens\":35},\"choices\":[]}",
				"data: [DONE]");

		List<String> tokens = new ArrayList<>();
		LlmTurnResult result = client.parseSseStream(sse, cfg, tokens::add);

		assertThat(tokens).containsExactly("Checking ", "menu...");
		assertThat(result.content()).isEqualTo("Checking menu...");
		assertThat(result.toolCalls()).hasSize(1);
		assertThat(result.toolCalls().get(0).id()).isEqualTo("call_1");
		assertThat(result.toolCalls().get(0).name()).isEqualTo("get_menu");
		assertThat(result.toolCalls().get(0).argumentsJson()).isEqualTo("{\"restaurantId\":\"R001\"}");
		assertThat(result.toolCalls().get(0).extraContent())
				.containsEntry("google", java.util.Map.of("thought_signature", "sig_abc123"));
		assertThat(result.promptTokens()).isEqualTo(120);
		assertThat(result.completionTokens()).isEqualTo(35);
	}
}
