package com.twiggy.genie.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "users")
public class UserEntity {

	@Id
	@Column(nullable = false)
	private UUID id;

	@Column(length = 255, unique = true)
	private String email;

	@Column(name = "password_hash", length = 255)
	private String passwordHash;

	@Column(name = "token_hash", length = 128, unique = true)
	private String tokenHash;

	@Column(columnDefinition = "TEXT")
	private String address;

	@Column(length = 100)
	private String city;

	@Column(length = 20, nullable = false)
	private String diet = "nonveg";

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb", nullable = false)
	private List<String> allergens = new ArrayList<>();

	@Column(name = "default_budget", precision = 10, scale = 2)
	private BigDecimal defaultBudget;

	@Column(name = "is_eval_user", nullable = false)
	private Boolean isEvalUser = Boolean.FALSE;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt = Instant.now();

	protected UserEntity() {
	}

	public UserEntity(
			UUID id,
			String email,
			String passwordHash,
			String tokenHash,
			String address,
			String city,
			String diet,
			List<String> allergens,
			BigDecimal defaultBudget,
			boolean isEvalUser,
			Instant createdAt) {
		this.id = id;
		this.email = email;
		this.passwordHash = passwordHash;
		this.tokenHash = tokenHash;
		this.address = address;
		this.city = city;
		this.diet = diet;
		this.allergens = allergens == null ? new ArrayList<>() : new ArrayList<>(allergens);
		this.defaultBudget = defaultBudget;
		this.isEvalUser = isEvalUser;
		this.createdAt = createdAt == null ? Instant.now() : createdAt;
	}

	public UUID getId() {
		return id;
	}

	public String getEmail() {
		return email;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public String getTokenHash() {
		return tokenHash;
	}

	public void setTokenHash(String tokenHash) {
		this.tokenHash = tokenHash;
	}

	public String getAddress() {
		return address;
	}

	public void setAddress(String address) {
		this.address = address;
	}

	public String getCity() {
		return city;
	}

	public void setCity(String city) {
		this.city = city;
	}

	public String getDiet() {
		return diet;
	}

	public void setDiet(String diet) {
		this.diet = diet;
	}

	public List<String> getAllergens() {
		return allergens;
	}

	public void setAllergens(List<String> allergens) {
		this.allergens = allergens == null ? new ArrayList<>() : new ArrayList<>(allergens);
	}

	public BigDecimal getDefaultBudget() {
		return defaultBudget;
	}

	public void setDefaultBudget(BigDecimal defaultBudget) {
		this.defaultBudget = defaultBudget;
	}

	public Boolean getIsEvalUser() {
		return isEvalUser;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
