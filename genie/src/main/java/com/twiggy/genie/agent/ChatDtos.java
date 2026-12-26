package com.twiggy.genie.agent;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class ChatDtos {

	private ChatDtos() {
	}

	public record ChatRequest(
			@Size(max = 128) String conversationId,
			@NotBlank @Size(max = 2000) String message) {
	}
}
