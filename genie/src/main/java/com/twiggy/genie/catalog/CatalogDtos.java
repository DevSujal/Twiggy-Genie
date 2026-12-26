package com.twiggy.genie.catalog;

import java.math.BigDecimal;
import java.util.List;

public final class CatalogDtos {

	private CatalogDtos() {
	}

	public record RestaurantSummary(
			String id,
			String name,
			String city,
			String cuisine,
			String description,
			double rating,
			String openHours,
			boolean isOpen,
			int priceBand,
			int deliveryEtaMinutes,
			BigDecimal minDishPrice,
			int matchingDishCount) {
	}

	public record DishSummary(
			String id,
			String restaurantId,
			String name,
			String vegType,
			boolean jainFriendly,
			int spiceLevel,
			List<String> allergens,
			BigDecimal price,
			int prepMinutes,
			double rating,
			boolean allowedForUser,
			String blockedReason) {
	}

	public record MenuResponse(
			RestaurantSummary restaurant,
			List<DishSummary> dishes) {
	}

	public record SearchCriteria(
			String city,
			String cuisine,
			String diet,
			BigDecimal maxPrice,
			Double minRating,
			Integer maxDeliveryEta,
			Boolean openOnly,
			String query,
			Integer limit) {
	}
}
