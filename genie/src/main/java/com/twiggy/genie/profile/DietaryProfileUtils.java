package com.twiggy.genie.profile;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Shared validation and normalization for dietary preferences and allergens.
 * Used by auth/eval/profile APIs now and by deterministic guardrails in M2/M5.
 */
public final class DietaryProfileUtils {

	public static final Set<String> VALID_DIETS = Set.of("veg", "eggetarian", "jain", "nonveg");

	private static final Map<String, String> ALLERGEN_ALIASES = Map.ofEntries(
			Map.entry("peanut", "peanut"),
			Map.entry("peanuts", "peanut"),
			Map.entry("groundnut", "peanut"),
			Map.entry("groundnuts", "peanut"),
			Map.entry("tree_nut", "tree_nut"),
			Map.entry("tree_nuts", "tree_nut"),
			Map.entry("treenut", "tree_nut"),
			Map.entry("treenuts", "tree_nut"),
			Map.entry("nuts", "tree_nut"),
			Map.entry("nut", "tree_nut"),
			Map.entry("egg", "egg"),
			Map.entry("eggs", "egg"),
			Map.entry("dairy", "dairy"),
			Map.entry("milk", "dairy"),
			Map.entry("lactose", "dairy"),
			Map.entry("gluten", "gluten"),
			Map.entry("wheat", "gluten"),
			Map.entry("shellfish", "shellfish"),
			Map.entry("soy", "soy"),
			Map.entry("soya", "soy"));

	private DietaryProfileUtils() {
	}

	public static String normalizeDiet(String rawDiet, String defaultDiet) {
		if (rawDiet == null || rawDiet.isBlank()) {
			return defaultDiet;
		}
		String normalized = rawDiet.trim().toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
		return switch (normalized) {
			case "veg", "vegetarian" -> "veg";
			case "jain" -> "jain";
			case "eggetarian", "egg" -> "eggetarian";
			case "nonveg", "nonvegetarian" -> "nonveg";
			default -> throw new IllegalArgumentException(
					"Invalid diet '" + rawDiet + "'. Allowed values: veg, eggetarian, jain, nonveg");
		};
	}

	public static List<String> normalizeAllergens(List<String> rawAllergens) {
		if (rawAllergens == null || rawAllergens.isEmpty()) {
			return List.of();
		}
		return rawAllergens.stream()
				.filter(s -> s != null && !s.isBlank())
				.map(DietaryProfileUtils::normalizeAllergen)
				.distinct()
				.toList();
	}

	public static String normalizeAllergen(String raw) {
		String cleaned = raw.trim().toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
		return ALLERGEN_ALIASES.getOrDefault(cleaned, cleaned);
	}
}
