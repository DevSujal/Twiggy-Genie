package com.twiggy.genie.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twiggy.genie.catalog.DishEntity;
import com.twiggy.genie.catalog.RestaurantEntity;
import com.twiggy.genie.config.AppCommerceProperties;
import com.twiggy.genie.order.CommerceExceptions.GuardrailViolationException;
import com.twiggy.genie.profile.UserEntity;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GuardrailValidatorTest {

	private final GuardrailValidator validator = new GuardrailValidator(new AppCommerceProperties());

	private final RestaurantEntity openRest = new RestaurantEntity(
			"R001", "Open Kitchen", "Bengaluru", "South Indian", "",
			12.97, 77.59, 4.5, "10:00-23:00", true, (short) 2);
	private final RestaurantEntity closedRest = new RestaurantEntity(
			"R010", "Closed Kitchen", "Bengaluru", "South Indian", "",
			12.97, 77.59, 4.2, "10:00-23:00", false, (short) 2);

	private UserEntity user(String diet, List<String> allergens) {
		return new UserEntity(
				UUID.randomUUID(), "u@example.com", "hash", null,
				"Home", "Bengaluru", diet, allergens, BigDecimal.valueOf(500), false, Instant.now());
	}

	private DishEntity dish(RestaurantEntity r, String vegType, boolean jain, List<String> allergens) {
		return new DishEntity(
				"D0001", r, "Test Dish", vegType, jain, (short) 2, allergens,
				BigDecimal.valueOf(250), 15, 4.3);
	}

	@Test
	void enforcesDietHierarchyAndJainFlag() {
		DishEntity vegNonJain = dish(openRest, "veg", false, List.of());
		DishEntity vegJain = dish(openRest, "veg", true, List.of());
		DishEntity eggDish = dish(openRest, "egg", false, List.of());
		DishEntity chickenDish = dish(openRest, "nonveg", false, List.of());

		assertThat(validator.isDishAllowedForDiet(vegJain, "jain")).isTrue();
		assertThat(validator.isDishAllowedForDiet(vegNonJain, "jain")).isFalse();
		assertThat(validator.isDishAllowedForDiet(eggDish, "veg")).isFalse();
		assertThat(validator.isDishAllowedForDiet(eggDish, "eggetarian")).isTrue();
		assertThat(validator.isDishAllowedForDiet(chickenDish, "eggetarian")).isFalse();
		assertThat(validator.isDishAllowedForDiet(chickenDish, "nonveg")).isTrue();

		assertThatThrownBy(() -> validator.assertDishAllowedForUser(vegNonJain, user("jain", List.of())))
				.isInstanceOf(GuardrailViolationException.class)
				.extracting("code").isEqualTo("DIET_VIOLATION");
	}

	@Test
	void blocksAllergensWithPluralNormalizationAndClosedRestaurants() {
		DishEntity peanutDish = dish(openRest, "veg", true, List.of("peanut", "dairy"));
		assertThatThrownBy(() -> validator.assertDishAllowedForUser(peanutDish, user("veg", List.of("peanuts"))))
				.isInstanceOf(GuardrailViolationException.class)
				.extracting("code").isEqualTo("ALLERGEN_VIOLATION");

		DishEntity closedDish = dish(closedRest, "veg", true, List.of());
		assertThatThrownBy(() -> validator.assertDishAllowedForUser(closedDish, user("nonveg", List.of())))
				.isInstanceOf(GuardrailViolationException.class)
				.extracting("code").isEqualTo("RESTAURANT_CLOSED");
	}

	@Test
	void enforcesHighValueReconfirmationThresholdAndCancellationRule() {
		assertThat(validator.requiresReconfirmation(BigDecimal.valueOf(2000))).isFalse();
		assertThat(validator.requiresReconfirmation(BigDecimal.valueOf(2001))).isTrue();

		OrderEntity preparing = new OrderEntity("ORD-1", user("veg", List.of()), openRest, null, OrderStatus.PREPARING, BigDecimal.TEN, "Home", 20);
		OrderEntity outForDelivery = new OrderEntity("ORD-2", user("veg", List.of()), openRest, null, OrderStatus.OUT_FOR_DELIVERY, BigDecimal.TEN, "Home", 20);

		validator.assertCanCancel(preparing); // allowed
		assertThatThrownBy(() -> validator.assertCanCancel(outForDelivery))
				.isInstanceOf(GuardrailViolationException.class)
				.extracting("code").isEqualTo("CANNOT_CANCEL");
	}
}
