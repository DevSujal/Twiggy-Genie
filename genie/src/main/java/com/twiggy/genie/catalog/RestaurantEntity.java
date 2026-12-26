package com.twiggy.genie.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "restaurants")
public class RestaurantEntity {

	@Id
	@Column(length = 16, nullable = false)
	private String id;

	@Column(length = 255, nullable = false)
	private String name;

	@Column(length = 100, nullable = false)
	private String city;

	@Column(length = 100, nullable = false)
	private String cuisine;

	@Column(columnDefinition = "TEXT", nullable = false)
	private String description = "";

	@Column(nullable = false)
	private Double lat;

	@Column(nullable = false)
	private Double lng;

	@Column(nullable = false)
	private Double rating = 0.0;

	@Column(name = "open_hours", length = 64, nullable = false)
	private String openHours;

	@Column(name = "is_open", nullable = false)
	private Boolean isOpen = Boolean.TRUE;

	@Column(name = "price_band", nullable = false)
	private Short priceBand;

	protected RestaurantEntity() {
	}

	public RestaurantEntity(
			String id,
			String name,
			String city,
			String cuisine,
			String description,
			Double lat,
			Double lng,
			Double rating,
			String openHours,
			Boolean isOpen,
			Short priceBand) {
		this.id = id;
		this.name = name;
		this.city = city;
		this.cuisine = cuisine;
		this.description = description;
		this.lat = lat;
		this.lng = lng;
		this.rating = rating;
		this.openHours = openHours;
		this.isOpen = isOpen;
		this.priceBand = priceBand;
	}

	public String getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getCity() {
		return city;
	}

	public String getCuisine() {
		return cuisine;
	}

	public String getDescription() {
		return description;
	}

	public Double getLat() {
		return lat;
	}

	public Double getLng() {
		return lng;
	}

	public Double getRating() {
		return rating;
	}

	public String getOpenHours() {
		return openHours;
	}

	public Boolean getIsOpen() {
		return isOpen;
	}

	public Short getPriceBand() {
		return priceBand;
	}
}
