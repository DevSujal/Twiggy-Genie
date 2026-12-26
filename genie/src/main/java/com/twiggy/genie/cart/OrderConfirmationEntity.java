package com.twiggy.genie.cart;

import com.twiggy.genie.profile.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "order_confirmations")
public class OrderConfirmationEntity {

	@Id
	@Column(length = 64, nullable = false)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private UserEntity user;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "cart_snapshot_json", columnDefinition = "jsonb", nullable = false)
	private String cartSnapshotJson;

	@Column(name = "total_amount", precision = 10, scale = 2, nullable = false)
	private BigDecimal totalAmount;

	@Column(name = "requires_reconfirmation", nullable = false)
	private Boolean requiresReconfirmation = Boolean.FALSE;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(name = "used_at")
	private Instant usedAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt = Instant.now();

	protected OrderConfirmationEntity() {
	}

	public OrderConfirmationEntity(
			String id,
			UserEntity user,
			String cartSnapshotJson,
			BigDecimal totalAmount,
			boolean requiresReconfirmation,
			Instant expiresAt) {
		this.id = id;
		this.user = user;
		this.cartSnapshotJson = cartSnapshotJson;
		this.totalAmount = totalAmount;
		this.requiresReconfirmation = requiresReconfirmation;
		this.expiresAt = expiresAt;
		this.createdAt = Instant.now();
	}

	public String getId() {
		return id;
	}

	public UserEntity getUser() {
		return user;
	}

	public String getCartSnapshotJson() {
		return cartSnapshotJson;
	}

	public BigDecimal getTotalAmount() {
		return totalAmount;
	}

	public Boolean getRequiresReconfirmation() {
		return requiresReconfirmation;
	}

	public Instant getExpiresAt() {
		return expiresAt;
	}

	public Instant getUsedAt() {
		return usedAt;
	}

	public void setUsedAt(Instant usedAt) {
		this.usedAt = usedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
