package com.twiggy.genie.mcp;

import com.twiggy.genie.cart.CartDtos.CartView;
import com.twiggy.genie.cart.CartDtos.OrderPreviewResponse;
import com.twiggy.genie.cart.CartService;
import com.twiggy.genie.catalog.CatalogDtos.MenuResponse;
import com.twiggy.genie.catalog.CatalogDtos.RestaurantSummary;
import com.twiggy.genie.catalog.CatalogDtos.SearchCriteria;
import com.twiggy.genie.catalog.CatalogService;
import com.twiggy.genie.order.CommerceExceptions.GuardrailViolationException;
import com.twiggy.genie.order.CommerceExceptions.ResourceNotFoundException;
import com.twiggy.genie.order.OrderDtos.OrderView;
import com.twiggy.genie.order.OrderService;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Executes the 8 Twiggy Genie MCP tools strictly within the authenticated user's scope,
 * delegating directly to the same domain services and deterministic guardrails as REST.
 */
@Component
public class McpToolExecutor {

	private static final Logger log = LoggerFactory.getLogger(McpToolExecutor.class);

	private final CatalogService catalogService;
	private final CartService cartService;
	private final OrderService orderService;

	public McpToolExecutor(
			CatalogService catalogService,
			CartService cartService,
			OrderService orderService) {
		this.catalogService = catalogService;
		this.cartService = cartService;
		this.orderService = orderService;
	}

	public ToolExecutionResult execute(UUID userId, String toolName, Map<String, Object> rawArgs) {
		Map<String, Object> args = rawArgs == null ? Map.of() : rawArgs;
		long startNs = System.nanoTime();
		ToolExecutionResult result;
		try {
			result = switch (toolName) {
				case "search_restaurants" -> executeSearchRestaurants(userId, args);
				case "get_menu" -> executeGetMenu(userId, args);
				case "add_to_cart" -> executeAddToCart(userId, args);
				case "view_cart" -> executeViewCart(userId);
				case "preview_order" -> executePreviewOrder(userId, args);
				case "place_order" -> executePlaceOrder(userId, args);
				case "track_order" -> executeTrackOrder(userId, args);
				case "cancel_order" -> executeCancelOrder(userId, args);
				default -> ToolExecutionResult.error("UNKNOWN_TOOL", "Unknown tool: " + toolName);
			};
		} catch (GuardrailViolationException ex) {
			result = ToolExecutionResult.error(ex.getCode(), ex.getMessage());
		} catch (ResourceNotFoundException ex) {
			result = ToolExecutionResult.error("NOT_FOUND", ex.getMessage());
		} catch (IllegalArgumentException ex) {
			result = ToolExecutionResult.error("INVALID_ARGUMENT", ex.getMessage());
		}
		long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
		if (result.isError()) {
			log.warn("Tool {} failed [{}] ({}ms): {}", toolName, result.errorCode(), durationMs, result.errorMessage());
		} else {
			log.info("Tool {} succeeded ({}ms, args={})", toolName, durationMs, args.keySet());
		}
		return result;
	}

	private ToolExecutionResult executeSearchRestaurants(UUID userId, Map<String, Object> args) {
		String diet = getString(args, "diet");
		if (diet == null && Boolean.TRUE.equals(getBoolean(args, "veg"))) {
			diet = "veg";
		}
		SearchCriteria criteria = new SearchCriteria(
				getString(args, "city"),
				getString(args, "cuisine"),
				diet,
				getBigDecimal(args, "maxPrice"),
				getDouble(args, "minRating"),
				getInteger(args, "maxDeliveryEta"),
				getBoolean(args, "openOnly"),
				getString(args, "query"),
				getInteger(args, "limit"));
		List<RestaurantSummary> results = catalogService.searchRestaurants(userId, criteria);
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("restaurants", results);
		payload.put("count", results.size());
		return ToolExecutionResult.ok(payload, null);
	}

	private ToolExecutionResult executeGetMenu(UUID userId, Map<String, Object> args) {
		String restaurantId = requireString(args, "restaurantId");
		MenuResponse menu = catalogService.getMenu(
				userId,
				restaurantId,
				getString(args, "diet"),
				getBigDecimal(args, "maxPrice"),
				getInteger(args, "maxSpiceLevel"),
				Boolean.TRUE.equals(getBoolean(args, "safeOnly")));
		return ToolExecutionResult.ok(menu, null);
	}

	private ToolExecutionResult executeAddToCart(UUID userId, Map<String, Object> args) {
		String dishId = requireString(args, "dishId");
		Integer qty = getInteger(args, "quantity");
		int quantity = qty == null ? 1 : qty;
		String notes = getString(args, "notes");
		boolean clearIfDifferent = Boolean.TRUE.equals(getBoolean(args, "clearIfDifferentRestaurant"));
		CartView cart = cartService.addToCart(userId, dishId, quantity, notes, clearIfDifferent);
		return ToolExecutionResult.ok(cart, cart);
	}

	private ToolExecutionResult executeViewCart(UUID userId) {
		CartView cart = cartService.viewCart(userId);
		return ToolExecutionResult.ok(cart, cart);
	}

	private ToolExecutionResult executePreviewOrder(UUID userId, Map<String, Object> args) {
		OrderPreviewResponse preview = cartService.previewOrder(userId, getString(args, "deliveryAddress"));
		return ToolExecutionResult.ok(preview, preview.cart());
	}

	private ToolExecutionResult executePlaceOrder(UUID userId, Map<String, Object> args) {
		String confirmationId = requireString(args, "confirmationId");
		boolean confirmHighValue = Boolean.TRUE.equals(getBoolean(args, "confirmHighValue"));
		OrderView order = orderService.placeOrder(userId, confirmationId, confirmHighValue, getString(args, "deliveryAddress"));
		CartView emptyOrCurrentCart = cartService.viewCart(userId);
		return ToolExecutionResult.ok(order, emptyOrCurrentCart);
	}

	private ToolExecutionResult executeTrackOrder(UUID userId, Map<String, Object> args) {
		OrderView order = orderService.trackOrder(userId, requireString(args, "orderId"));
		return ToolExecutionResult.ok(order, null);
	}

	private ToolExecutionResult executeCancelOrder(UUID userId, Map<String, Object> args) {
		OrderView order = orderService.cancelOrder(userId, requireString(args, "orderId"));
		return ToolExecutionResult.ok(order, null);
	}

	private static String requireString(Map<String, Object> args, String key) {
		String value = getString(args, key);
		if (value == null) {
			throw new IllegalArgumentException("Missing required argument: " + key);
		}
		return value;
	}

	private static String getString(Map<String, Object> args, String key) {
		Object val = args.get(key);
		if (val == null) {
			return null;
		}
		String s = val.toString().trim();
		return s.isEmpty() ? null : s;
	}

	private static Boolean getBoolean(Map<String, Object> args, String key) {
		Object val = args.get(key);
		if (val == null) {
			return null;
		}
		if (val instanceof Boolean b) {
			return b;
		}
		String s = val.toString().trim().toLowerCase();
		if (s.equals("true") || s.equals("1")) {
			return true;
		}
		if (s.equals("false") || s.equals("0")) {
			return false;
		}
		throw new IllegalArgumentException("Argument '" + key + "' must be a boolean.");
	}

	private static Integer getInteger(Map<String, Object> args, String key) {
		Object val = args.get(key);
		if (val == null) {
			return null;
		}
		if (val instanceof Number n) {
			return n.intValue();
		}
		try {
			return Integer.parseInt(val.toString().trim());
		} catch (NumberFormatException ex) {
			throw new IllegalArgumentException("Argument '" + key + "' must be an integer.");
		}
	}

	private static Double getDouble(Map<String, Object> args, String key) {
		Object val = args.get(key);
		if (val == null) {
			return null;
		}
		if (val instanceof Number n) {
			return n.doubleValue();
		}
		try {
			return Double.parseDouble(val.toString().trim());
		} catch (NumberFormatException ex) {
			throw new IllegalArgumentException("Argument '" + key + "' must be a number.");
		}
	}

	private static BigDecimal getBigDecimal(Map<String, Object> args, String key) {
		Object val = args.get(key);
		if (val == null) {
			return null;
		}
		try {
			return new BigDecimal(val.toString().trim());
		} catch (NumberFormatException ex) {
			throw new IllegalArgumentException("Argument '" + key + "' must be a valid decimal number.");
		}
	}

	public record ToolExecutionResult(
			boolean isError,
			Object payload,
			String errorCode,
			String errorMessage,
			CartView updatedCart) {

		public static ToolExecutionResult ok(Object payload, CartView updatedCart) {
			return new ToolExecutionResult(false, payload, null, null, updatedCart);
		}

		public static ToolExecutionResult error(String code, String message) {
			Map<String, Object> err = new LinkedHashMap<>();
			err.put("error", code);
			err.put("message", message);
			return new ToolExecutionResult(true, err, code, message, null);
		}
	}
}
