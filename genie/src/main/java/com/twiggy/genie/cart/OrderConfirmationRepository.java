package com.twiggy.genie.cart;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderConfirmationRepository extends JpaRepository<OrderConfirmationEntity, String> {

	Optional<OrderConfirmationEntity> findByIdAndUserId(String id, UUID userId);
}
