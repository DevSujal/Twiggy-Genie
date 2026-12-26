package com.twiggy.genie.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.twiggy.genie.cart.CartDtos.CartView;
import com.twiggy.genie.cart.CartService;
import com.twiggy.genie.catalog.CatalogService;
import com.twiggy.genie.mcp.McpToolExecutor.ToolExecutionResult;
import com.twiggy.genie.order.CommerceExceptions.GuardrailViolationException;
import com.twiggy.genie.order.OrderService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class McpToolExecutorTest {

	private CatalogService catalogService;
	private CartService cartService;
	private OrderService orderService;
	private McpToolExecutor executor;
	private UUID userId;

	@BeforeEach
	void setUp() {
		catalogService = mock(CatalogService.class);
		cartService = mock(CartService.class);
		orderService = mock(OrderService.class);
		executor = new McpToolExecutor(catalogService, cartService, orderService);
		userId = UUID.randomUUID();
	}

	@Test
	void delegatesAddToCartWithUserScopeAndReturnsCartSnapshot() {
		CartView expected = new CartView("R001", "Chaat Hub 1", true, List.of(), 2, BigDecimal.valueOf(500), 22, false);
		when(cartService.addToCart(userId, "D0001", 2, "less spicy", false)).thenReturn(expected);

		ToolExecutionResult result = executor.execute(userId, "add_to_cart", Map.of(
				"dishId", "D0001",
				"quantity", 2,
				"notes", "less spicy"));

		assertThat(result.isError()).isFalse();
		assertThat(result.payload()).isEqualTo(expected);
		assertThat(result.updatedCart()).isEqualTo(expected);
		verify(cartService).addToCart(userId, "D0001", 2, "less spicy", false);
	}

	@Test
	void convertsGuardrailViolationsIntoStructuredToolErrors() {
		when(cartService.addToCart(userId, "D0002", 1, null, false))
				.thenThrow(new GuardrailViolationException("DIET_VIOLATION", "Dish violates veg diet."));

		ToolExecutionResult result = executor.execute(userId, "add_to_cart", Map.of("dishId", "D0002"));

		assertThat(result.isError()).isTrue();
		assertThat(result.errorCode()).isEqualTo("DIET_VIOLATION");
		assertThat(result.updatedCart()).isNull();
	}

	@Test
	void rejectsMissingRequiredArguments() {
		ToolExecutionResult result = executor.execute(userId, "place_order", Map.of());

		assertThat(result.isError()).isTrue();
		assertThat(result.errorCode()).isEqualTo("INVALID_ARGUMENT");
	}
}
