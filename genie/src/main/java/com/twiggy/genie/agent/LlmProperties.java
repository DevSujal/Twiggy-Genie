package com.twiggy.genie.agent;

import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.llm")
public class LlmProperties {

	private String provider = "huggingface";
	private String baseUrl = "";
	private String model = "";
	private String hfToken = "";
	private String hfModel = "deepseek-ai/DeepSeek-V4.1-Flash-1214:fastest";
	private String geminiApiKey = "";
	private String groqApiKey = "";
	private String openrouterApiKey = "";
	private int timeoutSeconds = 60;
	private int maxToolIterations = 8;

	public String getProvider() {
		return provider;
	}

	public void setProvider(String provider) {
		this.provider = provider;
	}

	public String getBaseUrl() {
		return baseUrl;
	}

	public void setBaseUrl(String baseUrl) {
		this.baseUrl = baseUrl;
	}

	public String getModel() {
		return model;
	}

	public void setModel(String model) {
		this.model = model;
	}

	public String getHfToken() {
		return hfToken;
	}

	public void setHfToken(String hfToken) {
		this.hfToken = hfToken;
	}

	public String getHfModel() {
		return hfModel;
	}

	public void setHfModel(String hfModel) {
		this.hfModel = hfModel;
	}

	public String getGeminiApiKey() {
		return geminiApiKey;
	}

	public void setGeminiApiKey(String geminiApiKey) {
		this.geminiApiKey = geminiApiKey;
	}

	public String getGroqApiKey() {
		return groqApiKey;
	}

	public void setGroqApiKey(String groqApiKey) {
		this.groqApiKey = groqApiKey;
	}

	public String getOpenrouterApiKey() {
		return openrouterApiKey;
	}

	public void setOpenrouterApiKey(String openrouterApiKey) {
		this.openrouterApiKey = openrouterApiKey;
	}

	public int getTimeoutSeconds() {
		return timeoutSeconds;
	}

	public void setTimeoutSeconds(int timeoutSeconds) {
		this.timeoutSeconds = timeoutSeconds;
	}

	public int getMaxToolIterations() {
		return maxToolIterations;
	}

	public void setMaxToolIterations(int maxToolIterations) {
		this.maxToolIterations = maxToolIterations;
	}

	public ResolvedLlmConfig resolve() {
		String p = provider == null ? "huggingface" : provider.trim().toLowerCase(Locale.ROOT);
		String resolvedBaseUrl;
		String resolvedModel;
		String resolvedApiKey;

		switch (p) {
			case "gemini" -> {
				resolvedBaseUrl = fallback(baseUrl, "https://generativelanguage.googleapis.com/v1beta/openai");
				resolvedModel = fallback(model, "gemini-2.5-flash");
				resolvedApiKey = trim(geminiApiKey);
			}
			case "groq" -> {
				resolvedBaseUrl = fallback(baseUrl, "https://api.groq.com/openai/v1");
				resolvedModel = fallback(model, "llama-3.3-70b-versatile");
				resolvedApiKey = trim(groqApiKey);
			}
			case "openrouter" -> {
				resolvedBaseUrl = fallback(baseUrl, "https://openrouter.ai/api/v1");
				resolvedModel = fallback(model, "deepseek/deepseek-chat");
				resolvedApiKey = trim(openrouterApiKey);
			}
			case "huggingface", "hf" -> {
				p = "huggingface";
				resolvedBaseUrl = fallback(baseUrl, "https://router.huggingface.co/v1");
				resolvedModel = fallback(model, fallback(hfModel, "deepseek-ai/DeepSeek-V4.1-Flash-1214:fastest"));
				resolvedApiKey = trim(hfToken);
			}
			default -> throw new IllegalStateException(
					"Unsupported LLM_PROVIDER '" + provider + "'. Allowed: huggingface, gemini, groq, openrouter.");
		}
		if (resolvedBaseUrl.endsWith("/")) {
			resolvedBaseUrl = resolvedBaseUrl.substring(0, resolvedBaseUrl.length() - 1);
		}
		return new ResolvedLlmConfig(p, resolvedBaseUrl, resolvedModel, resolvedApiKey);
	}

	private static String fallback(String primary, String secondary) {
		String t = trim(primary);
		return t.isEmpty() ? trim(secondary) : t;
	}

	private static String trim(String value) {
		return value == null ? "" : value.trim();
	}

	public record ResolvedLlmConfig(String provider, String baseUrl, String model, String apiKey) {
		public boolean hasApiKey() {
			return apiKey != null && !apiKey.isBlank();
		}
	}
}
