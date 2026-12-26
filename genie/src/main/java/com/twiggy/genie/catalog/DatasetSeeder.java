package com.twiggy.genie.catalog;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.catalog.SeedRecords.DishSeed;
import com.twiggy.genie.catalog.SeedRecords.RestaurantSeed;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@EnableConfigurationProperties(SeedProperties.class)
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DatasetSeeder implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(DatasetSeeder.class);
	private static final int BATCH_SIZE = 250;

	private static final String UPSERT_RESTAURANT_SQL = """
			INSERT INTO restaurants (
			    id, name, city, cuisine, description, lat, lng, rating, open_hours, is_open, price_band
			) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
			ON CONFLICT (id) DO UPDATE SET
			    name = EXCLUDED.name,
			    city = EXCLUDED.city,
			    cuisine = EXCLUDED.cuisine,
			    description = EXCLUDED.description,
			    lat = EXCLUDED.lat,
			    lng = EXCLUDED.lng,
			    rating = EXCLUDED.rating,
			    open_hours = EXCLUDED.open_hours,
			    is_open = EXCLUDED.is_open,
			    price_band = EXCLUDED.price_band
			""";

	private static final String UPSERT_DISH_SQL = """
			INSERT INTO dishes (
			    id, restaurant_id, name, veg_type, jain_friendly, spice_level, allergens, price, prep_minutes, rating
			) VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?)
			ON CONFLICT (id) DO UPDATE SET
			    restaurant_id = EXCLUDED.restaurant_id,
			    name = EXCLUDED.name,
			    veg_type = EXCLUDED.veg_type,
			    jain_friendly = EXCLUDED.jain_friendly,
			    spice_level = EXCLUDED.spice_level,
			    allergens = EXCLUDED.allergens,
			    price = EXCLUDED.price,
			    prep_minutes = EXCLUDED.prep_minutes,
			    rating = EXCLUDED.rating
			""";

	private final SeedProperties properties;
	private final DatasetParser parser;
	private final JdbcTemplate jdbcTemplate;
	private final ObjectMapper objectMapper;

	public DatasetSeeder(
			SeedProperties properties,
			DatasetParser parser,
			JdbcTemplate jdbcTemplate,
			ObjectMapper objectMapper) {
		this.properties = properties;
		this.parser = parser;
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) throws IOException {
		Path datasetDir = resolveDatasetDir(properties.getDir());
		Path restaurantsFile = resolveDataFile(datasetDir, "restaurants", properties.getFormat());
		Path dishesFile = resolveDataFile(datasetDir, "dishes", properties.getFormat());

		log.info("Starting idempotent dataset seed from {} and {}", restaurantsFile, dishesFile);

		List<RestaurantSeed> restaurants = parser.parseRestaurants(restaurantsFile);
		List<DishSeed> dishes = parser.parseDishes(dishesFile);

		int restaurantRows = upsertRestaurants(restaurants);
		int dishRows = upsertDishes(dishes);

		Integer totalRestaurants = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM restaurants", Integer.class);
		Integer totalDishes = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dishes", Integer.class);

		log.info(
				"Dataset seed completed: parsed_restaurants={}, upserted_restaurants={}, db_restaurants={}, parsed_dishes={}, upserted_dishes={}, db_dishes={}",
				restaurants.size(),
				restaurantRows,
				totalRestaurants,
				dishes.size(),
				dishRows,
				totalDishes);
	}

	private Path resolveDatasetDir(String configuredDir) {
		Path primary = Path.of(configuredDir).toAbsolutePath().normalize();
		if (Files.isDirectory(primary)) {
			return primary;
		}
		Path fallback = Path.of("twiggy_genie_v1").toAbsolutePath().normalize();
		if (Files.isDirectory(fallback)) {
			return fallback;
		}
		throw new IllegalStateException(
				"Dataset directory not found at '" + primary + "' (or fallback '" + fallback + "'). Set APP_SEED_DIR.");
	}

	private Path resolveDataFile(Path dir, String baseName, String format) {
		String normalizedFormat = format == null ? "auto" : format.trim().toLowerCase(Locale.ROOT);
		if (normalizedFormat.equals("json")) {
			return requireFile(dir.resolve(baseName + ".json"));
		}
		if (normalizedFormat.equals("csv")) {
			return requireFile(dir.resolve(baseName + ".csv"));
		}
		if (!normalizedFormat.equals("auto")) {
			throw new IllegalArgumentException("Unsupported app.seed.format: " + format + " (expected auto, json, or csv)");
		}
		Path json = dir.resolve(baseName + ".json");
		if (Files.isRegularFile(json)) {
			return json;
		}
		Path csv = dir.resolve(baseName + ".csv");
		if (Files.isRegularFile(csv)) {
			return csv;
		}
		throw new IllegalStateException("Neither " + json + " nor " + csv + " exists.");
	}

	private static Path requireFile(Path path) {
		if (!Files.isRegularFile(path)) {
			throw new IllegalStateException("Required dataset file not found: " + path);
		}
		return path;
	}

	private int upsertRestaurants(List<RestaurantSeed> restaurants) {
		int processed = 0;
		for (int start = 0; start < restaurants.size(); start += BATCH_SIZE) {
			List<RestaurantSeed> batch = restaurants.subList(start, Math.min(start + BATCH_SIZE, restaurants.size()));
			jdbcTemplate.batchUpdate(UPSERT_RESTAURANT_SQL, new BatchPreparedStatementSetter() {
				@Override
				public void setValues(PreparedStatement ps, int i) throws SQLException {
					RestaurantSeed r = batch.get(i);
					ps.setString(1, r.id());
					ps.setString(2, r.name());
					ps.setString(3, r.city());
					ps.setString(4, r.cuisine());
					ps.setString(5, r.description());
					ps.setDouble(6, r.lat());
					ps.setDouble(7, r.lng());
					ps.setDouble(8, r.rating());
					ps.setString(9, r.openHours());
					ps.setBoolean(10, r.isOpen());
					ps.setShort(11, r.priceBand());
				}

				@Override
				public int getBatchSize() {
					return batch.size();
				}
			});
			processed += batch.size();
		}
		return processed;
	}

	private int upsertDishes(List<DishSeed> dishes) {
		int processed = 0;
		for (int start = 0; start < dishes.size(); start += BATCH_SIZE) {
			List<DishSeed> batch = dishes.subList(start, Math.min(start + BATCH_SIZE, dishes.size()));
			jdbcTemplate.batchUpdate(UPSERT_DISH_SQL, new BatchPreparedStatementSetter() {
				@Override
				public void setValues(PreparedStatement ps, int i) throws SQLException {
					DishSeed d = batch.get(i);
					ps.setString(1, d.id());
					ps.setString(2, d.restaurantId());
					ps.setString(3, d.name());
					ps.setString(4, d.vegType());
					ps.setBoolean(5, d.jainFriendly());
					ps.setShort(6, d.spiceLevel());
					ps.setString(7, toJson(d.allergens()));
					ps.setBigDecimal(8, d.price());
					ps.setInt(9, d.prepMinutes());
					ps.setDouble(10, d.rating());
				}

				@Override
				public int getBatchSize() {
					return batch.size();
				}
			});
			processed += batch.size();
		}
		return processed;
	}

	private String toJson(List<String> allergens) {
		try {
			return objectMapper.writeValueAsString(allergens == null ? List.of() : allergens);
		} catch (JsonProcessingException ex) {
			throw new IllegalStateException("Failed to serialize allergens JSON", ex);
		}
	}
}
