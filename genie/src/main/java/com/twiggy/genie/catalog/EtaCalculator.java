package com.twiggy.genie.catalog;

import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Computes delivery ETA = prepMinutes + distanceBasedTravelMinutes using haversine distance
 * from the restaurant's coordinates to the user's city center (or explicit coordinates).
 */
@Component
public class EtaCalculator {

	private static final double EARTH_RADIUS_KM = 6371.0;
	private static final double AVG_DELIVERY_SPEED_KM_PER_MIN = 0.4; // ~24 km/h urban traffic
	private static final int BASE_PICKUP_HANDOFF_MINUTES = 5;
	private static final int DEFAULT_TRAVEL_MINUTES = 12;
	private static final int MIN_TRAVEL_MINUTES = 6;
	private static final int MAX_TRAVEL_MINUTES = 45;

	private static final Map<String, double[]> CITY_CENTERS = Map.of(
			"bengaluru", new double[] {12.9716, 77.5946},
			"bangalore", new double[] {12.9716, 77.5946},
			"mumbai", new double[] {19.0760, 72.8777},
			"delhi", new double[] {28.6139, 77.2090},
			"hyderabad", new double[] {17.3850, 78.4867},
			"pune", new double[] {18.5204, 73.8567},
			"chennai", new double[] {13.0827, 80.2707});

	public int estimateDeliveryEtaMinutes(int prepMinutes, RestaurantEntity restaurant, String userCity) {
		int safePrep = Math.max(0, prepMinutes);
		return safePrep + estimateTravelMinutes(restaurant, userCity);
	}

	public int estimateTravelMinutes(RestaurantEntity restaurant, String userCity) {
		if (restaurant == null || restaurant.getLat() == null || restaurant.getLng() == null) {
			return DEFAULT_TRAVEL_MINUTES;
		}
		String lookupCity = (userCity != null && !userCity.isBlank()) ? userCity : restaurant.getCity();
		if (lookupCity == null || lookupCity.isBlank()) {
			return DEFAULT_TRAVEL_MINUTES;
		}
		double[] center = CITY_CENTERS.get(lookupCity.trim().toLowerCase(Locale.ROOT));
		if (center == null) {
			// Fallback to restaurant's own city center when user's city has no known coordinates
			center = restaurant.getCity() == null
					? null
					: CITY_CENTERS.get(restaurant.getCity().trim().toLowerCase(Locale.ROOT));
		}
		if (center == null) {
			return DEFAULT_TRAVEL_MINUTES;
		}
		double km = haversineKm(restaurant.getLat(), restaurant.getLng(), center[0], center[1]);
		int minutes = (int) Math.round(BASE_PICKUP_HANDOFF_MINUTES + (km / AVG_DELIVERY_SPEED_KM_PER_MIN));
		return Math.max(MIN_TRAVEL_MINUTES, Math.min(MAX_TRAVEL_MINUTES, minutes));
	}

	public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
		double dLat = Math.toRadians(lat2 - lat1);
		double dLng = Math.toRadians(lng2 - lng1);
		double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
				+ Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
				* Math.sin(dLng / 2) * Math.sin(dLng / 2);
		double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
		return EARTH_RADIUS_KM * c;
	}
}
