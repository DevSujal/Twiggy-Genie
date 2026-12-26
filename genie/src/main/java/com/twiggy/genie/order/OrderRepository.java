package com.twiggy.genie.order;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<OrderEntity, String> {

	Optional<OrderEntity> findByIdAndUserId(String id, UUID userId);

	List<OrderEntity> findByUserIdOrderByPlacedAtDesc(UUID userId);

	List<OrderEntity> findByStatusInAndStatusUpdatedAtBefore(Collection<OrderStatus> statuses, Instant cutoff);
}
