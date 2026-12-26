package com.twiggy.genie.catalog;

import com.twiggy.genie.catalog.CatalogDtos.DishSummary;
import com.twiggy.genie.catalog.CatalogDtos.MenuResponse;
import com.twiggy.genie.catalog.CatalogDtos.RestaurantSummary;
import com.twiggy.genie.catalog.CatalogDtos.SearchCriteria;
import com.twiggy.genie.order.CommerceExceptions.ResourceNotFoundException;
import com.twiggy.genie.order.GuardrailValidator;
import com.twiggy.genie.order.GuardrailValidator.CheckResult;
import com.twiggy.genie.profile.DietaryProfileUtils;
import com.twiggy.genie.profile.UserEntity;
import com.twiggy.genie.profile.UserRepository;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {

	private static final int DEFAULT_LIMIT = 20;
	private static final int MAX_LIMIT = 120;

	private final RestaurantRepository restaurantRepository;
	private final DishRepository dishRepository;
	private final UserRepository userRepository;
	private final EtaCalculator etaCalculator;
	private final PromptInjectionSanitizer sanitizer;
	private final GuardrailValidator guardrailValidator;

	public CatalogService(
			RestaurantRepository restaurantRepository,
			DishRepository dishRepository,
			UserRepository userRepository,
			EtaCalculator etaCalculator,
			PromptInjectionSanitizer sanitizer,
			GuardrailValidator guardrailValidator) {
		this.restaurantRepository = restaurantRepository;
		this.dishRepository = dishRepository;
		this.userRepository = userRepository;
		this.etaCalculator = etaCalculator;
		this.sanitizer = sanitizer;
		this.guardrailValidator = guardrailValidator;
	}

	@Transactional(readOnly = true)
	public List<RestaurantSummary> searchRestaurants(UUID userId, SearchCriteria criteria) {
		UserEntity user = userRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));

		String effectiveCity = trimToNull(criteria.city());
		String cuisineFilter = trimToNull(criteria.cuisine());
		String queryFilter = trimToNull(criteria.query());
		String effectiveDiet = criteria.diet() == null || criteria.diet().isBlank()
				? user.getDiet()
				: DietaryProfileUtils.normalizeDiet(criteria.diet(), user.getDiet());
		boolean openOnly = Boolean.TRUE.equals(criteria.openOnly());
		int limit = criteria.limit() == null
				? DEFAULT_LIMIT
				: Math.max(1, Math.min(MAX_LIMIT, criteria.limit()));

		List<RestaurantEntity> restaurants = restaurantRepository.findAll();
		Map<String, List<DishEntity>> dishesByRestaurant = dishRepository.findAll().stream()
				.collect(Collectors.groupingBy(d -> d.getRestaurant().getId()));

		return restaurants.stream()
				.filter(r -> effectiveCity == null || r.getCity().equalsIgnoreCase(effectiveCity))
				.filter(r -> cuisineFilter == null || r.getCuisine().toLowerCase(Locale.ROOT)
						.contains(cuisineFilter.toLowerCase(Locale.ROOT)))
				.filter(r -> !openOnly || Boolean.TRUE.equals(r.getIsOpen()))
				.filter(r -> criteria.minRating() == null || r.getRating() >= criteria.minRating())
				.map(r -> toRestaurantSummary(r, dishesByRestaurant.getOrDefault(r.getId(), List.of()), user, effectiveDiet, criteria.maxPrice(), queryFilter))
				.filter(summary -> summary.matchingDishCount() > 0 || (queryFilter == null && criteria.maxPrice() == null))
				.filter(summary -> criteria.maxDeliveryEta() == null || summary.deliveryEtaMinutes() <= criteria.maxDeliveryEta())
				.sorted(Comparator.comparing(RestaurantSummary::isOpen).reversed()
						.thenComparing(Comparator.comparingDouble(RestaurantSummary::rating).reversed())
						.thenComparingInt(RestaurantSummary::deliveryEtaMinutes))
				.limit(limit)
				.toList();
	}

	@Transactional(readOnly = true)
	public RestaurantSummary getRestaurant(UUID userId, String restaurantId) {
		UserEntity user = userRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
		RestaurantEntity restaurant = restaurantRepository.findById(restaurantId.trim())
				.orElseThrow(() -> new ResourceNotFoundException("Restaurant not found: " + restaurantId));
		List<DishEntity> dishes = dishRepository.findByRestaurantIdOrderByIdAsc(restaurant.getId());
		return toRestaurantSummary(restaurant, dishes, user, user.getDiet(), null, null);
	}

	@Transactional(readOnly = true)
	public MenuResponse getMenu(
			UUID userId,
			String restaurantId,
			String dietFilter,
			BigDecimal maxPrice,
			Integer maxSpiceLevel,
			boolean safeOnly) {
		UserEntity user = userRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
		RestaurantEntity restaurant = restaurantRepository.findById(restaurantId.trim())
				.orElseThrow(() -> new ResourceNotFoundException("Restaurant not found: " + restaurantId));

		String effectiveDiet = (dietFilter == null || dietFilter.isBlank())
				? null
				: DietaryProfileUtils.normalizeDiet(dietFilter, user.getDiet());

		List<DishEntity> allDishes = dishRepository.findByRestaurantIdOrderByIdAsc(restaurant.getId());
		List<DishSummary> mappedDishes = allDishes.stream()
				.filter(d -> maxPrice == null || d.getPrice().compareTo(maxPrice) <= 0)
				.filter(d -> maxSpiceLevel == null || d.getSpiceLevel() <= maxSpiceLevel)
				.filter(d -> effectiveDiet == null || guardrailValidator.isDishAllowedForDiet(d, effectiveDiet))
				.map(d -> toDishSummary(d, user))
				.filter(ds -> !safeOnly || ds.allowedForUser())
				.toList();

		RestaurantSummary summary = toRestaurantSummary(restaurant, allDishes, user, user.getDiet(), maxPrice, null);
		return new MenuResponse(summary, mappedDishes);
	}

	private RestaurantSummary toRestaurantSummary(
			RestaurantEntity restaurant,
			List<DishEntity> dishes,
			UserEntity user,
			String effectiveDiet,
			BigDecimal maxPrice,
			String queryFilter) {
		String qLower = queryFilter == null ? null : queryFilter.toLowerCase(Locale.ROOT);
		boolean restaurantMatchesQuery = qLower == null
				|| restaurant.getName().toLowerCase(Locale.ROOT).contains(qLower)
				|| restaurant.getCuisine().toLowerCase(Locale.ROOT).contains(qLower);

		List<DishEntity> matchingDishes = dishes.stream()
				.filter(d -> guardrailValidator.isDishAllowedForDiet(d, effectiveDiet))
				.filter(d -> guardrailValidator.findAllergenConflicts(d, user.getAllergens()).isEmpty())
				.filter(d -> maxPrice == null || d.getPrice().compareTo(maxPrice) <= 0)
				.filter(d -> restaurantMatchesQuery || d.getName().toLowerCase(Locale.ROOT).contains(qLower))
				.toList();

		int avgPrep = dishes.isEmpty()
				? 15
				: (int) Math.round(dishes.stream().mapToInt(DishEntity::getPrepMinutes).average().orElse(15));
		int eta = etaCalculator.estimateDeliveryEtaMinutes(avgPrep, restaurant, user.getCity());

		BigDecimal minPrice = matchingDishes.stream()
				.map(DishEntity::getPrice)
				.min(Comparator.naturalOrder())
				.or(() -> dishes.stream().map(DishEntity::getPrice).min(Comparator.naturalOrder()))
				.orElse(BigDecimal.ZERO);

		return new RestaurantSummary(
				restaurant.getId(),
				sanitizer.sanitize(restaurant.getName()),
				restaurant.getCity(),
				restaurant.getCuisine(),
				sanitizer.sanitize(restaurant.getDescription()),
				restaurant.getRating(),
				restaurant.getOpenHours(),
				Boolean.TRUE.equals(restaurant.getIsOpen()),
				restaurant.getPriceBand(),
				eta,
				minPrice,
				matchingDishes.size());
	}

	private DishSummary toDishSummary(DishEntity dish, UserEntity user) {
		Optional<CheckResult> check = guardrailValidator.checkDishAgainstUser(dish, user);
		boolean allowed = check.isEmpty();
		String reason = check.map(CheckResult::message).orElse(null);
		return new DishSummary(
				dish.getId(),
				dish.getRestaurant().getId(),
				sanitizer.sanitize(dish.getName()),
				dish.getVegType(),
				Boolean.TRUE.equals(dish.getJainFriendly()),
				dish.getSpiceLevel(),
				List.copyOf(dish.getAllergens()),
				dish.getPrice(),
				dish.getPrepMinutes(),
				dish.getRating(),
				allowed,
				reason);
	}

	private static String trimToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}
}
