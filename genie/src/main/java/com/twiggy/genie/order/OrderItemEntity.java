package com.twiggy.genie.order;

import com.twiggy.genie.catalog.DishEntity;
import com.twiggy.genie.profile.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "order_items")
public class OrderItemEntity {

	@Id
	@Column(nullable = false)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "order_id", nullable = false)
	private OrderEntity order;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private UserEntity user;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "dish_id", nullable = false)
	private DishEntity dish;

	@Column(name = "dish_name", length = 255, nullable = false)
	private String dishName;

	@Column(nullable = false)
	private Integer quantity;

	@Column(name = "unit_price", precision = 10, scale = 2, nullable = false)
	private BigDecimal unitPrice;

	protected OrderItemEntity() {
	}

	public OrderItemEntity(
			UUID id,
			OrderEntity order,
			UserEntity user,
			DishEntity dish,
			String dishName,
			Integer quantity,
			BigDecimal unitPrice) {
		this.id = id;
		this.order = order;
		this.user = user;
		this.dish = dish;
		this.dishName = dishName;
		this.quantity = quantity;
		this.unitPrice = unitPrice;
	}

	public UUID getId() {
		return id;
	}

	public OrderEntity getOrder() {
		return order;
	}

	public UserEntity getUser() {
		return user;
	}

	public DishEntity getDish() {
		return dish;
	}

	public String getDishName() {
		return dishName;
	}

	public Integer getQuantity() {
		return quantity;
	}

	public BigDecimal getUnitPrice() {
		return unitPrice;
	}
}
