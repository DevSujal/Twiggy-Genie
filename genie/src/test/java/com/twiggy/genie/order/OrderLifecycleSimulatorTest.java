package com.twiggy.genie.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.twiggy.genie.catalog.RestaurantEntity;
import com.twiggy.genie.config.AppCommerceProperties;
import com.twiggy.genie.profile.UserEntity;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderLifecycleSimulatorTest {

	@Test
	void advancesStatusesInOrderAndStopsAtDelivered() {
		assertThat(OrderLifecycleSimulator.nextStatus(OrderStatus.PLACED)).isEqualTo(OrderStatus.ACCEPTED);
		assertThat(OrderLifecycleSimulator.nextStatus(OrderStatus.ACCEPTED)).isEqualTo(OrderStatus.PREPARING);
		assertThat(OrderLifecycleSimulator.nextStatus(OrderStatus.PREPARING)).isEqualTo(OrderStatus.OUT_FOR_DELIVERY);
		assertThat(OrderLifecycleSimulator.nextStatus(OrderStatus.OUT_FOR_DELIVERY)).isEqualTo(OrderStatus.DELIVERED);
		assertThat(OrderLifecycleSimulator.nextStatus(OrderStatus.DELIVERED)).isNull();
		assertThat(OrderLifecycleSimulator.nextStatus(OrderStatus.CANCELLED)).isNull();
	}

	@Test
	void simulatorAdvancesDueOrders() {
		OrderRepository repo = mock(OrderRepository.class);
		AppCommerceProperties props = new AppCommerceProperties();
		props.setOrderSimulatorStepSeconds(20);
		props.setSimulatorEnabled(true);

		UserEntity user = new UserEntity(
				UUID.randomUUID(), "u@example.com", "h", null, "addr", "Bengaluru",
				"veg", List.of(), null, false, Instant.now());
		RestaurantEntity r = new RestaurantEntity(
				"R001", "Demo", "Bengaluru", "South Indian", "",
				12.97, 77.59, 4.5, "10:00-23:00", true, (short) 2);
		OrderEntity order = new OrderEntity(
				"ORD-1", user, r, null, OrderStatus.PLACED, BigDecimal.TEN, "addr", 20);
		order.setStatusUpdatedAt(Instant.now().minusSeconds(25));

		when(repo.findByStatusInAndStatusUpdatedAtBefore(any(), any())).thenReturn(List.of(order));
		when(repo.save(any(OrderEntity.class))).thenAnswer(inv -> inv.getArgument(0));

		int count = new OrderLifecycleSimulator(repo, props).advanceEligibleOrders();

		assertThat(count).isEqualTo(1);
		assertThat(order.getStatus()).isEqualTo(OrderStatus.ACCEPTED);
	}
}
