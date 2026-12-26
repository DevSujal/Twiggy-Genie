package com.twiggy.genie.catalog;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.catalog.SeedRecords.DishSeed;
import com.twiggy.genie.catalog.SeedRecords.RestaurantSeed;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class DatasetParser {

	private static final TypeReference<List<RestaurantSeed>> RESTAURANT_LIST_TYPE = new TypeReference<>() {};
	private static final TypeReference<List<DishSeed>> DISH_LIST_TYPE = new TypeReference<>() {};

	private final ObjectMapper objectMapper;

	public DatasetParser(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	public List<RestaurantSeed> parseRestaurants(Path file) throws IOException {
		String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
		if (name.endsWith(".json")) {
			List<RestaurantSeed> list = objectMapper.readValue(Files.readString(file, StandardCharsets.UTF_8), RESTAURANT_LIST_TYPE);
			return list.stream().map(this::validateRestaurant).toList();
		}
		if (name.endsWith(".csv")) {
			return parseRestaurantsCsv(file);
		}
		throw new IllegalArgumentException("Unsupported restaurant dataset file: " + file);
	}

	public List<DishSeed> parseDishes(Path file) throws IOException {
		String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
		if (name.endsWith(".json")) {
			List<DishSeed> list = objectMapper.readValue(Files.readString(file, StandardCharsets.UTF_8), DISH_LIST_TYPE);
			return list.stream().map(this::normalizeAndValidateDish).toList();
		}
		if (name.endsWith(".csv")) {
			return parseDishesCsv(file);
		}
		throw new IllegalArgumentException("Unsupported dish dataset file: " + file);
	}

	private List<RestaurantSeed> parseRestaurantsCsv(Path file) throws IOException {
		List<Map<String, String>> rows = readCsvRows(file);
		List<RestaurantSeed> result = new ArrayList<>(rows.size());
		for (Map<String, String> row : rows) {
			RestaurantSeed seed = new RestaurantSeed(
					requireValue(row, "id", file),
					requireValue(row, "name", file),
					requireValue(row, "city", file),
					requireValue(row, "cuisine", file),
					row.getOrDefault("description", ""),
					Double.parseDouble(requireValue(row, "lat", file)),
					Double.parseDouble(requireValue(row, "lng", file)),
					Double.parseDouble(requireValue(row, "rating", file)),
					requireValue(row, "open_hours", file),
					parseBoolean(requireValue(row, "is_open", file)),
					Short.parseShort(requireValue(row, "price_band", file)));
			result.add(validateRestaurant(seed));
		}
		return result;
	}

	private List<DishSeed> parseDishesCsv(Path file) throws IOException {
		List<Map<String, String>> rows = readCsvRows(file);
		List<DishSeed> result = new ArrayList<>(rows.size());
		for (Map<String, String> row : rows) {
			DishSeed seed = new DishSeed(
					requireValue(row, "id", file),
					requireValue(row, "restaurant_id", file),
					requireValue(row, "name", file),
					requireValue(row, "veg_type", file),
					parseBoolean(requireValue(row, "jain_friendly", file)),
					Short.parseShort(requireValue(row, "spice_level", file)),
					parseAllergens(row.getOrDefault("allergens", "")),
					new BigDecimal(requireValue(row, "price", file)),
					Integer.parseInt(requireValue(row, "prep_minutes", file)),
					Double.parseDouble(requireValue(row, "rating", file)));
			result.add(normalizeAndValidateDish(seed));
		}
		return result;
	}

	private RestaurantSeed validateRestaurant(RestaurantSeed seed) {
		if (seed.id() == null || seed.id().isBlank()) {
			throw new IllegalArgumentException("Restaurant row missing id");
		}
		if (seed.priceBand() < 1 || seed.priceBand() > 4) {
			throw new IllegalArgumentException("Invalid price_band for restaurant " + seed.id() + ": " + seed.priceBand());
		}
		String description = seed.description() == null ? "" : seed.description();
		return new RestaurantSeed(
				seed.id().trim(),
				seed.name().trim(),
				seed.city().trim(),
				seed.cuisine().trim(),
				description,
				seed.lat(),
				seed.lng(),
				seed.rating(),
				seed.openHours().trim(),
				seed.isOpen(),
				seed.priceBand());
	}

	private DishSeed normalizeAndValidateDish(DishSeed seed) {
		if (seed.id() == null || seed.id().isBlank()) {
			throw new IllegalArgumentException("Dish row missing id");
		}
		String vegType = seed.vegType() == null ? "" : seed.vegType().trim().toLowerCase(Locale.ROOT);
		if (!vegType.equals("veg") && !vegType.equals("egg") && !vegType.equals("nonveg")) {
			throw new IllegalArgumentException("Invalid veg_type for dish " + seed.id() + ": " + seed.vegType());
		}
		if (seed.spiceLevel() < 0 || seed.spiceLevel() > 5) {
			throw new IllegalArgumentException("Invalid spice_level for dish " + seed.id() + ": " + seed.spiceLevel());
		}
		List<String> allergens = seed.allergens() == null
				? List.of()
				: seed.allergens().stream()
						.map(String::trim)
						.filter(s -> !s.isEmpty())
						.map(s -> s.toLowerCase(Locale.ROOT))
						.distinct()
						.toList();
		return new DishSeed(
				seed.id().trim(),
				seed.restaurantId().trim(),
				seed.name().trim(),
				vegType,
				seed.jainFriendly(),
				seed.spiceLevel(),
				allergens,
				seed.price(),
				seed.prepMinutes(),
				seed.rating());
	}

	static boolean parseBoolean(String raw) {
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		return switch (normalized) {
			case "true", "1", "yes" -> true;
			case "false", "0", "no" -> false;
			default -> throw new IllegalArgumentException("Invalid boolean value: " + raw);
		};
	}

	static List<String> parseAllergens(String raw) {
		if (raw == null || raw.isBlank()) {
			return List.of();
		}
		return Arrays.stream(raw.split(";"))
				.map(String::trim)
				.filter(s -> !s.isEmpty())
				.map(s -> s.toLowerCase(Locale.ROOT))
				.distinct()
				.toList();
	}

	private static String requireValue(Map<String, String> row, String column, Path file) {
		String value = row.get(column);
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("Missing required column '" + column + "' in " + file);
		}
		return value.trim();
	}

	private static List<Map<String, String>> readCsvRows(Path file) throws IOException {
		String content = Files.readString(file, StandardCharsets.UTF_8);
		if (!content.isEmpty() && content.charAt(0) == '\uFEFF') {
			content = content.substring(1);
		}
		List<List<String>> records = parseCsv(content);
		if (records.isEmpty()) {
			return List.of();
		}
		List<String> headers = records.get(0).stream().map(String::trim).toList();
		List<Map<String, String>> rows = new ArrayList<>(Math.max(0, records.size() - 1));
		for (int i = 1; i < records.size(); i++) {
			List<String> fields = records.get(i);
			if (fields.size() == 1 && fields.get(0).isBlank()) {
				continue;
			}
			Map<String, String> row = new HashMap<>(headers.size());
			for (int c = 0; c < headers.size(); c++) {
				row.put(headers.get(c), c < fields.size() ? fields.get(c) : "");
			}
			rows.add(row);
		}
		return rows;
	}

	// RFC-4180 CSV parser supporting quoted fields, escaped quotes (""), and CRLF/LF newlines
	private static List<List<String>> parseCsv(String content) {
		List<List<String>> records = new ArrayList<>();
		List<String> currentRow = new ArrayList<>();
		StringBuilder field = new StringBuilder();
		boolean inQuotes = false;

		int len = content.length();
		for (int i = 0; i < len; i++) {
			char ch = content.charAt(i);
			if (inQuotes) {
				if (ch == '"') {
					if (i + 1 < len && content.charAt(i + 1) == '"') {
						field.append('"');
						i++;
					} else {
						inQuotes = false;
					}
				} else {
					field.append(ch);
				}
			} else if (ch == '"') {
				inQuotes = true;
			} else if (ch == ',') {
				currentRow.add(field.toString());
				field.setLength(0);
			} else if (ch == '\r') {
				if (i + 1 < len && content.charAt(i + 1) == '\n') {
					i++;
				}
				currentRow.add(field.toString());
				field.setLength(0);
				records.add(currentRow);
				currentRow = new ArrayList<>();
			} else if (ch == '\n') {
				currentRow.add(field.toString());
				field.setLength(0);
				records.add(currentRow);
				currentRow = new ArrayList<>();
			} else {
				field.append(ch);
			}
		}
		if (field.length() > 0 || !currentRow.isEmpty()) {
			currentRow.add(field.toString());
			records.add(currentRow);
		}
		return records;
	}
}
