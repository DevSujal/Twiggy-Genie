package com.twiggy.genie.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.agent.ChatDtos.ChatRequest;
import com.twiggy.genie.auth.AuthenticatedUser;
import com.twiggy.genie.config.RequestLoggingFilter;
import jakarta.annotation.PreDestroy;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Streaming SSE chat endpoint (M4 + G1) emitting:
 * tool_call, tool_result, token, cart_updated, and done events.
 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

	private static final Logger log = LoggerFactory.getLogger(ChatController.class);
	private static final long SSE_TIMEOUT_MS = 180_000L;

	private final GenieAgentService agentService;
	private final ObjectMapper objectMapper;
	private final ExecutorService executor;

	public ChatController(GenieAgentService agentService, ObjectMapper objectMapper) {
		this.agentService = agentService;
		this.objectMapper = objectMapper;
		AtomicInteger counter = new AtomicInteger(1);
		this.executor = Executors.newCachedThreadPool(r -> {
			Thread t = new Thread(r, "genie-chat-" + counter.getAndIncrement());
			t.setDaemon(true);
			return t;
		});
	}

	@PostMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter chat(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@Valid @RequestBody ChatRequest request) {
		SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
		String requestId = MDC.get(RequestLoggingFilter.MDC_REQUEST_ID);
		String userIdStr = currentUser.userId().toString();

		executor.submit(() -> {
			if (requestId != null) {
				MDC.put(RequestLoggingFilter.MDC_REQUEST_ID, requestId);
			}
			MDC.put(RequestLoggingFilter.MDC_USER_ID, userIdStr);
			try {
				agentService.runTurn(
						currentUser.userId(),
						request.conversationId(),
						request.message(),
						(eventName, data) -> sendEvent(emitter, eventName, data));
				emitter.complete();
			} catch (Exception ex) {
				log.warn("SSE chat stream terminated with error: {}", ex.getMessage());
				emitter.completeWithError(ex);
			} finally {
				MDC.remove(RequestLoggingFilter.MDC_REQUEST_ID);
				MDC.remove(RequestLoggingFilter.MDC_USER_ID);
			}
		});

		return emitter;
	}

	@DeleteMapping("/{conversationId}")
	public ResponseEntity<Void> clearConversation(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@PathVariable String conversationId) {
		agentService.clearConversation(currentUser.userId(), conversationId);
		return ResponseEntity.noContent().build();
	}

	private void sendEvent(SseEmitter emitter, String eventName, Object data) {
		try {
			String json = objectMapper.writeValueAsString(data);
			emitter.send(SseEmitter.event().name(eventName).data(json, MediaType.APPLICATION_JSON));
		} catch (IOException | IllegalStateException ex) {
			log.debug("Client disconnected during SSE event '{}'", eventName);
		}
	}

	@PreDestroy
	void shutdown() {
		executor.shutdown();
	}
}
