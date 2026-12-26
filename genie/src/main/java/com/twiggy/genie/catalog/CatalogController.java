package com.twiggy.genie.catalog;

import com.twiggy.genie.auth.AuthenticatedUser;
import com.twiggy.genie.catalog.CatalogDtos.MenuResponse;
import com.twiggy.genie.catalog.CatalogDtos.RestaurantSummary;
import com.twiggy.genie.catalog.CatalogDtos.SearchCriteria;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/restaurants")
public class CatalogController {

	private final CatalogService catalogService;

	public CatalogController(CatalogService catalogService) {
		this.catalogService = catalogService;
	}

	@GetMapping
	public List<RestaurantSummary> searchRestaurants(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@RequestParam(required = false) String city,
			@RequestParam(required = false) String cuisine,
			@RequestParam(required = false) String diet,
			@RequestParam(required = false) String veg,
			@RequestParam(required = false) BigDecimal maxPrice,
			@RequestParam(required = false) Double minRating,
			@RequestParam(required = false) Integer maxDeliveryEta,
			@RequestParam(required = false) Boolean openOnly,
			@RequestParam(name = "q", required = false) String query,
			@RequestParam(required = false) Integer limit) {
		String effectiveDiet = (diet != null && !diet.isBlank()) ? diet : veg;
		SearchCriteria criteria = new SearchCriteria(
				city, cuisine, effectiveDiet, maxPrice, minRating, maxDeliveryEta, openOnly, query, limit);
		return catalogService.searchRestaurants(currentUser.userId(), criteria);
	}

	@GetMapping("/{restaurantId}")
	public RestaurantSummary getRestaurant(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@PathVariable String restaurantId) {
		return catalogService.getRestaurant(currentUser.userId(), restaurantId);
	}

	@GetMapping("/{restaurantId}/menu")
	public MenuResponse getMenu(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@PathVariable String restaurantId,
			@RequestParam(required = false) String diet,
			@RequestParam(required = false) BigDecimal maxPrice,
			@RequestParam(required = false) Integer maxSpiceLevel,
			@RequestParam(defaultValue = "false") boolean safeOnly) {
		return catalogService.getMenu(currentUser.userId(), restaurantId, diet, maxPrice, maxSpiceLevel, safeOnly);
	}
}
