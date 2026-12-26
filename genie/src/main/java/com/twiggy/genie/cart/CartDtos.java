package com.twiggy.genie.cart;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class CartDtos {

	private CartDtos() {
	}

	public record AddToCartRequest(
			@NotBlank @Size(max = 16) String dishId,
			@Min(1) Integer quantity,
			@Size(max = 300) String notes,
			Boolean clearIfDifferentRestaurant) {
	}

	public record UpdateCartItemRequest(
			@Min(0) Integer quantity,
			@Size(max = 300) String notes) {
	}

	public record CartItemView(
			String dishId,
			String dishName,
			String vegType,
			boolean jainFriendly,
			int spiceLevel,
			List<String> allergens,
			int quantity,
			BigDecimal unitPrice,
			BigDecimal lineTotal,
			String notes) {
	}

	public record CartView(
			String restaurantId,
			String restaurantName,
			Boolean restaurantOpen,
			List<CartItemView> items,
			int itemCount,
			BigDecimal subtotal,
			int estimatedEtaMinutes,
			boolean requiresHighValueReconfirmation) {
	}

	public record OrderPreviewResponse(
			String confirmationId,
			Instant expiresAt,
			long ttlSeconds,
			boolean requiresReconfirmation,
			String reconfirmationMessage,
			String deliveryAddress,
			CartView cart,
			BigDecimal totalAmount) {
	}
}
