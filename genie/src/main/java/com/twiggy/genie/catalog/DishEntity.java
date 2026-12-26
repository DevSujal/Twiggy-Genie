package com.twiggy.genie.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "dishes")
public class DishEntity {

	@Id
	@Column(length = 16, nullable = false)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "restaurant_id", nullable = false)
	private RestaurantEntity restaurant;

	@Column(length = 255, nullable = false)
	private String name;

	@Column(name = "veg_type", length = 16, nullable = false)
	private String vegType;

	@Column(name = "jain_friendly", nullable = false)
	private Boolean jainFriendly = Boolean.FALSE;

	@Column(name = "spice_level", nullable = false)
	private Short spiceLevel;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb", nullable = false)
	private List<String> allergens = new ArrayList<>();

	@Column(precision = 10, scale = 2, nullable = false)
	private BigDecimal price;

	@Column(name = "prep_minutes", nullable = false)
	private Integer prepMinutes;

	@Column(nullable = false)
	private Double rating = 0.0;

	protected DishEntity() {
	}

	public DishEntity(
			String id,
			RestaurantEntity restaurant,
			String name,
			String vegType,
			Boolean jainFriendly,
			Short spiceLevel,
			List<String> allergens,
			BigDecimal price,
			Integer prepMinutes,
			Double rating) {
		this.id = id;
		this.restaurant = restaurant;
		this.name = name;
		this.vegType = vegType;
		this.jainFriendly = jainFriendly;
		this.spiceLevel = spiceLevel;
		this.allergens = allergens == null ? new ArrayList<>() : new ArrayList<>(allergens);
		this.price = price;
		this.prepMinutes = prepMinutes;
		this.rating = rating;
	}

	public String getId() {
		return id;
	}

	public RestaurantEntity getRestaurant() {
		return restaurant;
	}

	public String getName() {
		return name;
	}

	public String getVegType() {
		return vegType;
	}

	public Boolean getJainFriendly() {
		return jainFriendly;
	}

	public Short getSpiceLevel() {
		return spiceLevel;
	}

	public List<String> getAllergens() {
		return allergens;
	}

	public BigDecimal getPrice() {
		return price;
	}

	public Integer getPrepMinutes() {
		return prepMinutes;
	}

	public Double getRating() {
		return rating;
	}
}
