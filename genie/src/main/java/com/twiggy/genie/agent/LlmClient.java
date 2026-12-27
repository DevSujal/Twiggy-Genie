package com.twiggy.genie.agent;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public interface LlmClient {

	LlmTurnResult streamChat(
			List<Map<String, Object>> messages,
			List<Map<String, Object>> tools,
			Consumer<String> onToken);

	record ToolCall(String id, String name, String argumentsJson, Map<String, Object> extraContent) {
		public ToolCall(String id, String name, String argumentsJson) {
			this(id, name, argumentsJson, null);
		}
	}

	record LlmTurnResult(
			String content,
			List<ToolCall> toolCalls,
			String provider,
			String model,
			int promptTokens,
			int completionTokens) {

		public boolean hasToolCalls() {
			return toolCalls != null && !toolCalls.isEmpty();
		}
	}

	class LlmProviderException extends RuntimeException {
		public LlmProviderException(String message) {
			super(message);
		}

		public LlmProviderException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
