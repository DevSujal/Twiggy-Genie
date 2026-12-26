package com.twiggy.genie.cart;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartItemRepository extends JpaRepository<CartItemEntity, UUID> {

	List<CartItemEntity> findByCartIdAndUserIdOrderByCreatedAtAsc(UUID cartId, UUID userId);

	Optional<CartItemEntity> findByCartIdAndDishIdAndUserId(UUID cartId, String dishId, UUID userId);

	void deleteByCartIdAndUserId(UUID cartId, UUID userId);
}
