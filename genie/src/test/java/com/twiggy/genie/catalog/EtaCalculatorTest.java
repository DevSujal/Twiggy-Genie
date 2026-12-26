package com.twiggy.genie.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EtaCalculatorTest {

	private final EtaCalculator calculator = new EtaCalculator();

	@Test
	void addsDistanceBasedTravelToPrepMinutes() {
		RestaurantEntity near = new RestaurantEntity(
				"R001", "Near", "Bengaluru", "South Indian", "",
				12.9750, 77.5960, 4.5, "10:00-23:00", true, (short) 2);
		RestaurantEntity far = new RestaurantEntity(
				"R002", "Far", "Bengaluru", "South Indian", "",
				13.0600, 77.6500, 4.5, "10:00-23:00", true, (short) 2);

		int nearEta = calculator.estimateDeliveryEtaMinutes(15, near, "Bengaluru");
		int farEta = calculator.estimateDeliveryEtaMinutes(15, far, "Bengaluru");

		assertThat(nearEta).isGreaterThan(15);
		assertThat(farEta).isGreaterThan(nearEta);
	}

	@Test
	void fallsBackGracefullyForUnknownCity() {
		RestaurantEntity restaurant = new RestaurantEntity(
				"R003", "Demo", "Nagpur", "North Indian", "",
				21.1458, 79.0882, 4.2, "10:00-23:00", true, (short) 2);

		assertThat(calculator.estimateDeliveryEtaMinutes(18, restaurant, "Nagpur")).isEqualTo(30);
	}
}
