package com.twiggy.genie.mcp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Typed MCP tool catalog exposing the 8 Twiggy Genie tools with JSON Schema
 * inputSchema and outputSchema definitions (shared by /mcp and the M4 chat agent).
 */
@Component
public class McpToolRegistry {

	private final List<McpToolDefinition> tools;
	private final Map<String, McpToolDefinition> toolsByName;

	public McpToolRegistry() {
		this.tools = List.of(
				searchRestaurantsTool(),
				getMenuTool(),
				addToCartTool(),
				viewCartTool(),
				previewOrderTool(),
				placeOrderTool(),
				trackOrderTool(),
				cancelOrderTool());
		this.toolsByName = tools.stream()
				.collect(Collectors.toUnmodifiableMap(McpToolDefinition::name, Function.identity()));
	}

	public List<McpToolDefinition> listTools() {
		return tools;
	}

	public Optional<McpToolDefinition> findTool(String name) {
		if (name == null) {
			return Optional.empty();
		}
		return Optional.ofNullable(toolsByName.get(name));
	}

	private McpToolDefinition searchRestaurantsTool() {
		Map<String, Object> props = orderedMap(
				"city", prop("string", "City name to filter restaurants (e.g. Bengaluru, Mumbai, Delhi, Hyderabad, Pune, Chennai)."),
				"cuisine", prop("string", "Cuisine filter (e.g. South Indian, North Indian, Chinese, Biryani, Desserts, Healthy, Seafood, Street Food)."),
				"diet", enumProp("string", List.of("veg", "eggetarian", "jain", "nonveg"), "Optional dietary filter. Defaults to the user's profile diet."),
				"veg", prop("boolean", "If true, filters to veg-only restaurants/dishes."),
				"maxPrice", prop("number", "Maximum dish price in INR."),
				"minRating", prop("number", "Minimum restaurant rating (0 to 5)."),
				"maxDeliveryEta", prop("integer", "Maximum estimated delivery time in minutes (prep + distance travel)."),
				"openOnly", prop("boolean", "If true, returns only currently open restaurants."),
				"query", prop("string", "Free-text search against restaurant name, cuisine, or dish name."),
				"limit", prop("integer", "Maximum number of restaurants to return (1 to 120, default 20)."));

		Map<String, Object> output = objectSchema(
				orderedMap(
						"restaurants", arraySchema(objectSchema(
								orderedMap(
										"id", prop("string", "Restaurant ID (e.g. R001)."),
										"name", prop("string", "Sanitized restaurant name."),
										"city", prop("string", "City."),
										"cuisine", prop("string", "Cuisine."),
										"description", prop("string", "Prompt-injection sanitized description."),
										"rating", prop("number", "Average rating."),
										"openHours", prop("string", "Opening hours."),
										"isOpen", prop("boolean", "Whether restaurant is currently accepting orders."),
										"priceBand", prop("integer", "Price band (1 to 4)."),
										"deliveryEtaMinutes", prop("integer", "Estimated delivery ETA in minutes."),
										"minDishPrice", prop("number", "Minimum matching dish price."),
										"matchingDishCount", prop("integer", "Count of dishes matching filters & user guardrails.")),
								List.of("id", "name", "city", "cuisine", "isOpen", "deliveryEtaMinutes"))),
						"count", prop("integer", "Total restaurants returned.")),
				List.of("restaurants", "count"));

		return new McpToolDefinition(
				"search_restaurants",
				"Search Twiggy restaurants with cuisine, diet/veg, price, rating, open status, and delivery ETA filters. Descriptions are sanitized.",
				objectSchema(props, List.of()),
				output);
	}

	private McpToolDefinition getMenuTool() {
		Map<String, Object> props = orderedMap(
				"restaurantId", prop("string", "Exact restaurant ID (e.g. R001)."),
				"diet", enumProp("string", List.of("veg", "eggetarian", "jain", "nonveg"), "Optional dietary filter."),
				"maxPrice", prop("number", "Maximum dish price in INR."),
				"maxSpiceLevel", prop("integer", "Maximum spice level (0 to 5)."),
				"safeOnly", prop("boolean", "If true, returns only dishes allowed under the user's diet and allergen profile."));

		Map<String, Object> output = objectSchema(
				orderedMap(
						"restaurant", prop("object", "Sanitized restaurant summary including isOpen and deliveryEtaMinutes."),
						"dishes", arraySchema(objectSchema(
								orderedMap(
										"id", prop("string", "Dish ID (e.g. D0001)."),
										"restaurantId", prop("string", "Parent restaurant ID."),
										"name", prop("string", "Sanitized dish name."),
										"vegType", enumProp("string", List.of("veg", "egg", "nonveg"), "Dish veg classification."),
										"jainFriendly", prop("boolean", "Whether dish is Jain-friendly."),
										"spiceLevel", prop("integer", "Spice level (0 to 5)."),
										"allergens", arraySchema(prop("string", "Allergen code.")),
										"price", prop("number", "Price in INR."),
										"prepMinutes", prop("integer", "Prep time in minutes."),
										"rating", prop("number", "Dish rating."),
										"allowedForUser", prop("boolean", "Whether dish passes the user's diet and allergen guardrails."),
										"blockedReason", prop("string", "Reason dish is blocked, if disallowed.")),
								List.of("id", "restaurantId", "name", "vegType", "price", "allowedForUser")))),
				List.of("restaurant", "dishes"));

		return new McpToolDefinition(
				"get_menu",
				"Fetch the menu for a restaurant by ID (e.g. R001). Marks whether each dish is allowed under the authenticated user's diet and allergen profile.",
				objectSchema(props, List.of("restaurantId")),
				output);
	}

	private McpToolDefinition addToCartTool() {
		Map<String, Object> props = orderedMap(
				"dishId", prop("string", "Exact dish ID to add (e.g. D0001)."),
				"quantity", prop("integer", "Quantity to add (minimum 1, default 1)."),
				"notes", prop("string", "Optional preparation notes (e.g. less spicy)."),
				"clearIfDifferentRestaurant", prop("boolean", "Set true to replace an existing cart from another restaurant."));

		return new McpToolDefinition(
				"add_to_cart",
				"Add a dish to the authenticated user's cart. Hard-blocks closed restaurants, diet violations, and allergen conflicts in code.",
				objectSchema(props, List.of("dishId")),
				cartOutputSchema());
	}

	private McpToolDefinition viewCartTool() {
		return new McpToolDefinition(
				"view_cart",
				"View the authenticated user's current cart, subtotal, ETA, and whether high-value (> ₹2,000) re-confirmation is required.",
				objectSchema(Map.of(), List.of()),
				cartOutputSchema());
	}

	private McpToolDefinition previewOrderTool() {
		Map<String, Object> props = orderedMap(
				"deliveryAddress", prop("string", "Optional delivery address override for this order."));

		Map<String, Object> output = objectSchema(
				orderedMap(
						"confirmationId", prop("string", "Single-use, TTL-expiring confirmation ID required by place_order."),
						"expiresAt", prop("string", "ISO-8601 expiration timestamp."),
						"ttlSeconds", prop("integer", "Confirmation validity window in seconds."),
						"requiresReconfirmation", prop("boolean", "True if total exceeds ₹2,000 and explicit re-confirmation is required."),
						"reconfirmationMessage", prop("string", "Message explaining high-value re-confirmation when required."),
						"deliveryAddress", prop("string", "Resolved delivery address."),
						"totalAmount", prop("number", "Total order amount in INR."),
						"cart", prop("object", "Snapshot of the cart being confirmed.")),
				List.of("confirmationId", "expiresAt", "ttlSeconds", "requiresReconfirmation", "totalAmount", "cart"));

		return new McpToolDefinition(
				"preview_order",
				"Validate the cart and generate a single-use, TTL-bound confirmationId. Always call this and obtain explicit user confirmation before place_order.",
				objectSchema(props, List.of()),
				output);
	}

	private McpToolDefinition placeOrderTool() {
		Map<String, Object> props = orderedMap(
				"confirmationId", prop("string", "Single-use confirmationId returned by preview_order."),
				"confirmHighValue", prop("boolean", "Must be true when order total exceeds ₹2,000 after explicit user re-confirmation."),
				"deliveryAddress", prop("string", "Optional delivery address override."));

		return new McpToolDefinition(
				"place_order",
				"Place an order using a valid, unused, non-expired confirmationId from preview_order. Enforces open restaurant, diet/allergen, and > ₹2,000 re-confirmation guardrails.",
				objectSchema(props, List.of("confirmationId")),
				orderOutputSchema());
	}

	private McpToolDefinition trackOrderTool() {
		Map<String, Object> props = orderedMap(
				"orderId", prop("string", "Order ID returned by place_order (e.g. ORD-XXXXXXXX)."));

		return new McpToolDefinition(
				"track_order",
				"Get the latest status, ETA, and items for an order belonging to the authenticated user.",
				objectSchema(props, List.of("orderId")),
				orderOutputSchema());
	}

	private McpToolDefinition cancelOrderTool() {
		Map<String, Object> props = orderedMap(
				"orderId", prop("string", "Order ID to cancel. Allowed only before status reaches OUT_FOR_DELIVERY."));

		return new McpToolDefinition(
				"cancel_order",
				"Cancel an order belonging to the authenticated user if its status is before OUT_FOR_DELIVERY.",
				objectSchema(props, List.of("orderId")),
				orderOutputSchema());
	}

	private Map<String, Object> cartOutputSchema() {
		return objectSchema(
				orderedMap(
						"restaurantId", prop("string", "Restaurant ID for items in cart, or null if empty."),
						"restaurantName", prop("string", "Sanitized restaurant name."),
						"restaurantOpen", prop("boolean", "Whether restaurant is open."),
						"items", arraySchema(prop("object", "Cart line item.")),
						"itemCount", prop("integer", "Total quantity across items."),
						"subtotal", prop("number", "Cart subtotal in INR."),
						"estimatedEtaMinutes", prop("integer", "Estimated delivery ETA in minutes."),
						"requiresHighValueReconfirmation", prop("boolean", "True when subtotal exceeds ₹2,000.")),
				List.of("items", "itemCount", "subtotal", "requiresHighValueReconfirmation"));
	}

	private Map<String, Object> orderOutputSchema() {
		return objectSchema(
				orderedMap(
						"orderId", prop("string", "Order ID."),
						"restaurantId", prop("string", "Restaurant ID."),
						"restaurantName", prop("string", "Sanitized restaurant name."),
						"status", enumProp("string", List.of("PLACED", "ACCEPTED", "PREPARING", "OUT_FOR_DELIVERY", "DELIVERED", "CANCELLED"), "Order lifecycle status."),
						"cancellable", prop("boolean", "True if order can still be cancelled."),
						"totalAmount", prop("number", "Total amount in INR."),
						"deliveryAddress", prop("string", "Delivery address."),
						"etaMinutes", prop("integer", "Estimated delivery ETA in minutes."),
						"confirmationId", prop("string", "Confirmation ID consumed by this order."),
						"placedAt", prop("string", "Order creation timestamp."),
						"statusUpdatedAt", prop("string", "Last status transition timestamp."),
						"cancelledAt", prop("string", "Cancellation timestamp if cancelled."),
						"items", arraySchema(prop("object", "Ordered dish line item."))),
				List.of("orderId", "restaurantId", "status", "totalAmount", "items"));
	}

	private static Map<String, Object> objectSchema(Map<String, Object> properties, List<String> required) {
		Map<String, Object> schema = new LinkedHashMap<>();
		schema.put("type", "object");
		schema.put("properties", properties);
		if (required != null && !required.isEmpty()) {
			schema.put("required", required);
		}
		schema.put("additionalProperties", false);
		return schema;
	}

	private static Map<String, Object> arraySchema(Map<String, Object> items) {
		return orderedMap("type", "array", "items", items);
	}

	private static Map<String, Object> prop(String type, String description) {
		return orderedMap("type", type, "description", description);
	}

	private static Map<String, Object> enumProp(String type, List<String> values, String description) {
		return orderedMap("type", type, "enum", values, "description", description);
	}

	private static Map<String, Object> orderedMap(Object... kvPairs) {
		Map<String, Object> map = new LinkedHashMap<>();
		for (int i = 0; i < kvPairs.length; i += 2) {
			map.put((String) kvPairs[i], kvPairs[i + 1]);
		}
		return map;
	}
}
