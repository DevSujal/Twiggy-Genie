package com.twiggy.genie.order;

import com.twiggy.genie.config.AppCommerceProperties;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Automatically advances active orders every ORDER_SIMULATOR_STEP_SECONDS (default 20s):
 * PLACED -> ACCEPTED -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED.
 */
@Component
public class OrderLifecycleSimulator {

	private static final Logger log = LoggerFactory.getLogger(OrderLifecycleSimulator.class);

	private static final List<OrderStatus> ACTIVE_STATUSES = List.of(
			OrderStatus.PLACED,
			OrderStatus.ACCEPTED,
			OrderStatus.PREPARING,
			OrderStatus.OUT_FOR_DELIVERY);

	private final OrderRepository orderRepository;
	private final AppCommerceProperties properties;

	public OrderLifecycleSimulator(OrderRepository orderRepository, AppCommerceProperties properties) {
		this.orderRepository = orderRepository;
		this.properties = properties;
	}

	@Scheduled(fixedDelay = 5000L, initialDelay = 5000L)
	@Transactional
	public int advanceEligibleOrders() {
		if (!properties.isSimulatorEnabled()) {
			return 0;
		}
		long stepSeconds = Math.max(1L, properties.getOrderSimulatorStepSeconds());
		Instant now = Instant.now();
		Instant cutoff = now.minusSeconds(stepSeconds);

		List<OrderEntity> dueOrders = orderRepository.findByStatusInAndStatusUpdatedAtBefore(ACTIVE_STATUSES, cutoff);
		if (dueOrders.isEmpty()) {
			return 0;
		}
		int advanced = 0;
		for (OrderEntity order : dueOrders) {
			OrderStatus next = nextStatus(order.getStatus());
			if (next != null) {
				OrderStatus prev = order.getStatus();
				order.setStatus(next);
				order.setStatusUpdatedAt(now);
				orderRepository.save(order);
				log.info("Order {} transitioned {} -> {}", order.getId(), prev, next);
				advanced++;
			}
		}
		return advanced;
	}

	public static OrderStatus nextStatus(OrderStatus current) {
		return switch (current) {
			case PLACED -> OrderStatus.ACCEPTED;
			case ACCEPTED -> OrderStatus.PREPARING;
			case PREPARING -> OrderStatus.OUT_FOR_DELIVERY;
			case OUT_FOR_DELIVERY -> OrderStatus.DELIVERED;
			case DELIVERED, CANCELLED -> null;
		};
	}
}
