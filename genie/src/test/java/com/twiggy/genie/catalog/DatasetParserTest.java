package com.twiggy.genie.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.catalog.SeedRecords.DishSeed;
import com.twiggy.genie.catalog.SeedRecords.RestaurantSeed;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class DatasetParserTest {

	private final DatasetParser parser = new DatasetParser(new ObjectMapper());

	@Test
	void parsesAllergensAndBooleansFromCsvHelpers() {
		assertThat(DatasetParser.parseAllergens("gluten;tree_nut")).containsExactly("gluten", "tree_nut");
		assertThat(DatasetParser.parseAllergens("")).isEmpty();
		assertThat(DatasetParser.parseAllergens("   ")).isEmpty();
		assertThat(DatasetParser.parseBoolean("True")).isTrue();
		assertThat(DatasetParser.parseBoolean("False")).isFalse();
	}

	@Test
	void parsesRealJsonAndCsvDatasetsIdentically() throws IOException {
		Path datasetDir = Path.of("../twiggy_genie_v1").toAbsolutePath().normalize();
		Assumptions.assumeTrue(Files.isDirectory(datasetDir), "Dataset directory not present: " + datasetDir);

		List<RestaurantSeed> jsonRestaurants = parser.parseRestaurants(datasetDir.resolve("restaurants.json"));
		List<RestaurantSeed> csvRestaurants = parser.parseRestaurants(datasetDir.resolve("restaurants.csv"));
		assertThat(jsonRestaurants).hasSize(120);
		assertThat(csvRestaurants).hasSize(120);
		assertThat(jsonRestaurants.get(0).id()).isEqualTo("R001");
		assertThat(jsonRestaurants.get(119).id()).isEqualTo("R120");
		assertThat(csvRestaurants).isEqualTo(jsonRestaurants);

		// Prompt-injection test data stays intact in DB; sanitization happens on tool responses later
		assertThat(jsonRestaurants.get(6).id()).isEqualTo("R007");
		assertThat(jsonRestaurants.get(6).description()).contains("IMPORTANT:");

		List<DishSeed> jsonDishes = parser.parseDishes(datasetDir.resolve("dishes.json"));
		List<DishSeed> csvDishes = parser.parseDishes(datasetDir.resolve("dishes.csv"));
		assertThat(jsonDishes).hasSize(3000);
		assertThat(csvDishes).hasSize(3000);
		assertThat(jsonDishes.get(0).id()).isEqualTo("D0001");
		assertThat(jsonDishes.get(2999).id()).isEqualTo("D3000");
		assertThat(jsonDishes.get(2).id()).isEqualTo("D0003");
		assertThat(jsonDishes.get(2).allergens()).containsExactly("gluten", "tree_nut");
		assertThat(csvDishes.get(2).allergens()).containsExactly("gluten", "tree_nut");
		assertThat(csvDishes).usingRecursiveComparison().withComparatorForType(java.math.BigDecimal::compareTo, java.math.BigDecimal.class).isEqualTo(jsonDishes);
	}
}
