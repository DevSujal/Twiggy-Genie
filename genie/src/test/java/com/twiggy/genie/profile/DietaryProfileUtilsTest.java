package com.twiggy.genie.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class DietaryProfileUtilsTest {

	@Test
	void normalizesValidDietsAndDefaults() {
		assertThat(DietaryProfileUtils.normalizeDiet(null, "nonveg")).isEqualTo("nonveg");
		assertThat(DietaryProfileUtils.normalizeDiet("  ", "veg")).isEqualTo("veg");
		assertThat(DietaryProfileUtils.normalizeDiet("JAIN", "nonveg")).isEqualTo("jain");
		assertThat(DietaryProfileUtils.normalizeDiet("non-veg", "veg")).isEqualTo("nonveg");
		assertThat(DietaryProfileUtils.normalizeDiet("eggetarian", "veg")).isEqualTo("eggetarian");
	}

	@Test
	void rejectsUnknownDiet() {
		assertThatThrownBy(() -> DietaryProfileUtils.normalizeDiet("keto", "veg"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("veg, eggetarian, jain, nonveg");
	}

	@Test
	void normalizesAllergenPluralsAndDuplicates() {
		assertThat(DietaryProfileUtils.normalizeAllergens(List.of("Peanuts", "peanut", "Tree Nuts", "Eggs", "milk")))
				.containsExactly("peanut", "tree_nut", "egg", "dairy");
	}
}
