package com.twiggy.genie.cart;

import com.twiggy.genie.catalog.DishEntity;
import com.twiggy.genie.profile.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
		name = "cart_items",
		uniqueConstraints = @UniqueConstraint(name = "uq_cart_items_cart_dish", columnNames = {"cart_id", "dish_id"}))
public class CartItemEntity {

	@Id
	@Column(nullable = false)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "cart_id", nullable = false)
	private CartEntity cart;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private UserEntity user;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "dish_id", nullable = false)
	private DishEntity dish;

	@Column(nullable = false)
	private Integer quantity;

	@Column(name = "unit_price", precision = 10, scale = 2, nullable = false)
	private BigDecimal unitPrice;

	@Column(columnDefinition = "TEXT")
	private String notes;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt = Instant.now();

	protected CartItemEntity() {
	}

	public CartItemEntity(
			UUID id,
			CartEntity cart,
			UserEntity user,
			DishEntity dish,
			Integer quantity,
			BigDecimal unitPrice,
			String notes) {
		this.id = id;
		this.cart = cart;
		this.user = user;
		this.dish = dish;
		this.quantity = quantity;
		this.unitPrice = unitPrice;
		this.notes = notes;
		this.createdAt = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public CartEntity getCart() {
		return cart;
	}

	public UserEntity getUser() {
		return user;
	}

	public DishEntity getDish() {
		return dish;
	}

	public Integer getQuantity() {
		return quantity;
	}

	public void setQuantity(Integer quantity) {
		this.quantity = quantity;
	}

	public BigDecimal getUnitPrice() {
		return unitPrice;
	}

	public void setUnitPrice(BigDecimal unitPrice) {
		this.unitPrice = unitPrice;
	}

	public String getNotes() {
		return notes;
	}

	public void setNotes(String notes) {
		this.notes = notes;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
