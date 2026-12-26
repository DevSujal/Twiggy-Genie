package com.twiggy.genie.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.agent.LlmClient.LlmTurnResult;
import com.twiggy.genie.agent.LlmClient.ToolCall;
import com.twiggy.genie.cart.CartDtos.CartView;
import com.twiggy.genie.cart.CartService;
import com.twiggy.genie.mcp.McpToolExecutor;
import com.twiggy.genie.mcp.McpToolExecutor.ToolExecutionResult;
import com.twiggy.genie.mcp.McpToolRegistry;
import com.twiggy.genie.profile.UserEntity;
import com.twiggy.genie.profile.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GenieAgentServiceTest {

	private LlmClient llmClient;
	private McpToolExecutor mcpToolExecutor;
	private CartService cartService;
	private UserRepository userRepository;
	private ConversationMemoryStore memoryStore;
	private GenieAgentService agentService;
	private UserEntity user;

	@BeforeEach
	void setUp() {
		llmClient = mock(LlmClient.class);
		mcpToolExecutor = mock(McpToolExecutor.class);
		cartService = mock(CartService.class);
		userRepository = mock(UserRepository.class);
		memoryStore = new ConversationMemoryStore();
		agentService = new GenieAgentService(
				llmClient,
				new LlmProperties(),
				new McpToolRegistry(),
				mcpToolExecutor,
				cartService,
				userRepository,
				memoryStore,
				new ObjectMapper());
		user = new UserEntity(
				UUID.randomUUID(), "u@example.com", "h", null, "12 MG Road", "Bengaluru",
				"veg", List.of("peanut"), BigDecimal.valueOf(500), false, Instant.now());
		when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
	}

	@Test
	@SuppressWarnings("unchecked")
	void emitsToolCallToolResultCartUpdatedTokenAndDoneEvents() {
		CartView cart = new CartView("R001", "Chaat Hub 1", true, List.of(), 2, BigDecimal.valueOf(500), 22, false);
		when(mcpToolExecutor.execute(eq(user.getId()), eq("add_to_cart"), any()))
				.thenReturn(ToolExecutionResult.ok(cart, cart));

		when(llmClient.streamChat(any(), any(), any()))
				.thenReturn(new LlmTurnResult(
						"",
						List.of(new ToolCall("c1", "add_to_cart", "{\"dishId\":\"D0001\",\"quantity\":2}")),
						"huggingface", "test-model", 10, 10))
				.thenAnswer(inv -> {
					Consumer<String> onToken = inv.getArgument(2);
					onToken.accept("Added 2 dosas to your cart.");
					return new LlmTurnResult("Added 2 dosas to your cart.", List.of(), "huggingface", "test-model", 20, 8);
				});

		List<String> eventNames = new ArrayList<>();
		agentService.runTurn(user.getId(), "conv_1", "add 2 dosas", (name, data) -> eventNames.add(name));

		assertThat(eventNames).containsExactly("tool_call", "tool_result", "cart_updated", "token", "done");
	}

	@Test
	void blocksPlaceOrderWithoutExplicitUserConfirmation() {
		when(llmClient.streamChat(any(), any(), any()))
				.thenReturn(new LlmTurnResult(
						"",
						List.of(new ToolCall("c1", "place_order", "{\"confirmationId\":\"cfm_abc\"}")),
						"huggingface", "test-model", 10, 10))
				.thenReturn(new LlmTurnResult(
						"Please confirm with 'yes' first.", List.of(), "huggingface", "test-model", 20, 8));

		List<Map<String, Object>> results = new ArrayList<>();
		agentService.runTurn(user.getId(), "conv_2", "show me south indian food", (name, data) -> {
			if ("tool_result".equals(name)) {
				@SuppressWarnings("unchecked")
				Map<String, Object> m = (Map<String, Object>) data;
				results.add(m);
			}
		});

		verify(mcpToolExecutor, never()).execute(eq(user.getId()), eq("place_order"), any());
		assertThat(results).hasSize(1);
		assertThat(results.get(0).get("isError")).isEqualTo(true);
		assertThat(results.get(0).get("summary").toString()).contains("USER_CONFIRMATION_REQUIRED");
	}

	@Test
	void isolatesConversationMemoryPerUser() {
		UUID otherUserId = UUID.randomUUID();
		memoryStore.append(user.getId(), "same_id", Map.of("role", "user", "content", "secret order"));

		assertThat(memoryStore.getMessages(user.getId(), "same_id")).hasSize(1);
		assertThat(memoryStore.getMessages(otherUserId, "same_id")).isEmpty();
	}
}
