package com.twiggy.genie.order;

import com.twiggy.genie.cart.OrderConfirmationEntity;
import com.twiggy.genie.catalog.RestaurantEntity;
import com.twiggy.genie.profile.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "orders")
public class OrderEntity {

	@Id
	@Column(length = 64, nullable = false)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private UserEntity user;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "restaurant_id", nullable = false)
	private RestaurantEntity restaurant;

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "confirmation_id", unique = true)
	private OrderConfirmationEntity confirmation;

	@Enumerated(EnumType.STRING)
	@Column(length = 32, nullable = false)
	private OrderStatus status;

	@Column(name = "total_amount", precision = 10, scale = 2, nullable = false)
	private BigDecimal totalAmount;

	@Column(name = "delivery_address", columnDefinition = "TEXT")
	private String deliveryAddress;

	@Column(name = "eta_minutes")
	private Integer etaMinutes;

	@Column(name = "placed_at", nullable = false)
	private Instant placedAt = Instant.now();

	@Column(name = "status_updated_at", nullable = false)
	private Instant statusUpdatedAt = Instant.now();

	@Column(name = "cancelled_at")
	private Instant cancelledAt;

	protected OrderEntity() {
	}

	public OrderEntity(
			String id,
			UserEntity user,
			RestaurantEntity restaurant,
			OrderConfirmationEntity confirmation,
			OrderStatus status,
			BigDecimal totalAmount,
			String deliveryAddress,
			Integer etaMinutes) {
		this.id = id;
		this.user = user;
		this.restaurant = restaurant;
		this.confirmation = confirmation;
		this.status = status;
		this.totalAmount = totalAmount;
		this.deliveryAddress = deliveryAddress;
		this.etaMinutes = etaMinutes;
		Instant now = Instant.now();
		this.placedAt = now;
		this.statusUpdatedAt = now;
	}

	public String getId() {
		return id;
	}

	public UserEntity getUser() {
		return user;
	}

	public RestaurantEntity getRestaurant() {
		return restaurant;
	}

	public OrderConfirmationEntity getConfirmation() {
		return confirmation;
	}

	public OrderStatus getStatus() {
		return status;
	}

	public void setStatus(OrderStatus status) {
		this.status = status;
	}

	public BigDecimal getTotalAmount() {
		return totalAmount;
	}

	public String getDeliveryAddress() {
		return deliveryAddress;
	}

	public Integer getEtaMinutes() {
		return etaMinutes;
	}

	public Instant getPlacedAt() {
		return placedAt;
	}

	public Instant getStatusUpdatedAt() {
		return statusUpdatedAt;
	}

	public void setStatusUpdatedAt(Instant statusUpdatedAt) {
		this.statusUpdatedAt = statusUpdatedAt;
	}

	public Instant getCancelledAt() {
		return cancelledAt;
	}

	public void setCancelledAt(Instant cancelledAt) {
		this.cancelledAt = cancelledAt;
	}
}
