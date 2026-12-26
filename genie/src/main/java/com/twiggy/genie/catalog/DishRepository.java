package com.twiggy.genie.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DishRepository extends JpaRepository<DishEntity, String> {

	List<DishEntity> findByRestaurantIdOrderByIdAsc(String restaurantId);
}
