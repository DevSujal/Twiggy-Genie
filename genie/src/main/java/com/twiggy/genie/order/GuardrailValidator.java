package com.twiggy.genie.order;

import com.twiggy.genie.catalog.DishEntity;
import com.twiggy.genie.catalog.RestaurantEntity;
import com.twiggy.genie.config.AppCommerceProperties;
import com.twiggy.genie.order.CommerceExceptions.GuardrailViolationException;
import com.twiggy.genie.profile.DietaryProfileUtils;
import com.twiggy.genie.profile.UserEntity;
import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Deterministic code-level guardrails (M5).
 * Enforced in Java services so REST, MCP, and Agent Chat cannot bypass them.
 */
@Component
public class GuardrailValidator {

	private static final Set<OrderStatus> CANCELLABLE_STATUSES = Set.of(
			OrderStatus.PLACED,
			OrderStatus.ACCEPTED,
			OrderStatus.PREPARING);

	private final AppCommerceProperties properties;

	public GuardrailValidator(AppCommerceProperties properties) {
		this.properties = properties;
	}

	public void assertRestaurantOpen(RestaurantEntity restaurant) {
		if (!Boolean.TRUE.equals(restaurant.getIsOpen())) {
			throw new GuardrailViolationException(
					"RESTAURANT_CLOSED",
					"Restaurant '" + restaurant.getName() + "' (" + restaurant.getId() + ") is currently closed and cannot accept orders.",
					HttpStatus.CONFLICT);
		}
	}

	public void assertDishAllowedForUser(DishEntity dish, UserEntity user) {
		assertRestaurantOpen(dish.getRestaurant());
		Optional<CheckResult> violation = checkDishAgainstUser(dish, user);
		if (violation.isPresent()) {
			throw new GuardrailViolationException(
					violation.get().code(),
					violation.get().message(),
					HttpStatus.UNPROCESSABLE_ENTITY);
		}
	}

	public Optional<CheckResult> checkDishAgainstUser(DishEntity dish, UserEntity user) {
		String diet = DietaryProfileUtils.normalizeDiet(user.getDiet(), "nonveg");
		if (!isDishAllowedForDiet(dish, diet)) {
			String msg = "Dish '" + dish.getName() + "' (" + dish.getId() + ") violates your '" + diet + "' dietary restriction.";
			return Optional.of(new CheckResult("DIET_VIOLATION", msg));
		}
		List<String> conflicts = findAllergenConflicts(dish, user.getAllergens());
		if (!conflicts.isEmpty()) {
			String msg = "Dish '" + dish.getName() + "' (" + dish.getId() + ") contains restricted allergen(s): "
					+ String.join(", ", conflicts) + ".";
			return Optional.of(new CheckResult("ALLERGEN_VIOLATION", msg));
		}
		return Optional.empty();
	}

	public boolean isDishAllowedForDiet(DishEntity dish, String rawDiet) {
		String diet = DietaryProfileUtils.normalizeDiet(rawDiet, "nonveg");
		String vegType = dish.getVegType() == null ? "" : dish.getVegType().trim().toLowerCase(Locale.ROOT);
		return switch (diet) {
			case "jain" -> vegType.equals("veg") && Boolean.TRUE.equals(dish.getJainFriendly());
			case "veg" -> vegType.equals("veg");
			case "eggetarian" -> vegType.equals("veg") || vegType.equals("egg");
			case "nonveg" -> true;
			default -> true;
		};
	}

	public List<String> findAllergenConflicts(DishEntity dish, List<String> userAllergens) {
		if (userAllergens == null || userAllergens.isEmpty()) {
			return List.of();
		}
		Set<String> blocked = new LinkedHashSet<>(DietaryProfileUtils.normalizeAllergens(userAllergens));
		Set<String> dishAllergens = new LinkedHashSet<>(DietaryProfileUtils.normalizeAllergens(dish.getAllergens()));
		if ("egg".equalsIgnoreCase(dish.getVegType())) {
			dishAllergens.add("egg");
		}
		return blocked.stream()
				.filter(dishAllergens::contains)
				.toList();
	}

	public boolean requiresReconfirmation(BigDecimal totalAmount) {
		return totalAmount != null && totalAmount.compareTo(properties.getReconfirmationThreshold()) > 0;
	}

	public void assertCanCancel(OrderEntity order) {
		if (order.getStatus() == OrderStatus.CANCELLED) {
			throw new GuardrailViolationException(
					"ALREADY_CANCELLED",
					"Order " + order.getId() + " is already cancelled.",
					HttpStatus.CONFLICT);
		}
		if (!CANCELLABLE_STATUSES.contains(order.getStatus())) {
			throw new GuardrailViolationException(
					"CANNOT_CANCEL",
					"Order " + order.getId() + " cannot be cancelled once status is " + order.getStatus()
							+ ". Cancellation is only allowed before OUT_FOR_DELIVERY.",
					HttpStatus.CONFLICT);
		}
	}

	public record CheckResult(String code, String message) {
	}
}
