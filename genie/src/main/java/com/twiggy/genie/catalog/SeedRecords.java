package com.twiggy.genie.catalog;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;

public final class SeedRecords {

	private SeedRecords() {
	}

	public record RestaurantSeed(
			String id,
			String name,
			String city,
			String cuisine,
			String description,
			double lat,
			double lng,
			double rating,
			@JsonProperty("open_hours") String openHours,
			@JsonProperty("is_open") boolean isOpen,
			@JsonProperty("price_band") short priceBand) {
	}

	public record DishSeed(
			String id,
			@JsonProperty("restaurant_id") String restaurantId,
			String name,
			@JsonProperty("veg_type") String vegType,
			@JsonProperty("jain_friendly") boolean jainFriendly,
			@JsonProperty("spice_level") short spiceLevel,
			List<String> allergens,
			BigDecimal price,
			@JsonProperty("prep_minutes") int prepMinutes,
			double rating) {
	}
}
