package com.twiggy.genie.order;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {

	private OrderDtos() {
	}

	public record PreviewOrderRequest(
			@Size(max = 500) String deliveryAddress) {
	}

	public record PlaceOrderRequest(
			@NotBlank @Size(max = 64) String confirmationId,
			Boolean confirmHighValue,
			@Size(max = 500) String deliveryAddress) {
	}

	public record OrderItemView(
			String dishId,
			String dishName,
			int quantity,
			BigDecimal unitPrice,
			BigDecimal lineTotal) {
	}

	public record OrderView(
			String orderId,
			String restaurantId,
			String restaurantName,
			OrderStatus status,
			boolean cancellable,
			BigDecimal totalAmount,
			String deliveryAddress,
			Integer etaMinutes,
			String confirmationId,
			Instant placedAt,
			Instant statusUpdatedAt,
			Instant cancelledAt,
			List<OrderItemView> items) {
	}
}
