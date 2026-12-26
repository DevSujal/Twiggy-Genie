package com.twiggy.genie.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twiggy.genie.agent.LlmProperties.ResolvedLlmConfig;
import org.junit.jupiter.api.Test;

class LlmPropertiesTest {

	@Test
	void resolvesAllFourSupportedProviders() {
		LlmProperties props = new LlmProperties();

		props.setProvider("huggingface");
		props.setHfToken("hf_test");
		ResolvedLlmConfig hf = props.resolve();
		assertThat(hf.baseUrl()).isEqualTo("https://router.huggingface.co/v1");
		assertThat(hf.model()).isEqualTo("deepseek-ai/DeepSeek-V4.1-Flash-1214:fastest");
		assertThat(hf.hasApiKey()).isTrue();

		props.setProvider("gemini");
		props.setGeminiApiKey("gem_test");
		ResolvedLlmConfig gem = props.resolve();
		assertThat(gem.baseUrl()).isEqualTo("https://generativelanguage.googleapis.com/v1beta/openai");
		assertThat(gem.model()).isEqualTo("gemini-2.5-flash");

		props.setProvider("groq");
		props.setGroqApiKey("groq_test");
		ResolvedLlmConfig groq = props.resolve();
		assertThat(groq.baseUrl()).isEqualTo("https://api.groq.com/openai/v1");
		assertThat(groq.model()).isEqualTo("llama-3.3-70b-versatile");

		props.setProvider("openrouter");
		props.setOpenrouterApiKey("or_test");
		ResolvedLlmConfig or = props.resolve();
		assertThat(or.baseUrl()).isEqualTo("https://openrouter.ai/api/v1");
		assertThat(or.model()).isEqualTo("deepseek/deepseek-chat");
	}

	@Test
	void rejectsUnsupportedProvider() {
		LlmProperties props = new LlmProperties();
		props.setProvider("unknown_llm");
		assertThatThrownBy(props::resolve).isInstanceOf(IllegalStateException.class);
	}
}
