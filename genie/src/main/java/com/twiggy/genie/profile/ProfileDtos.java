package com.twiggy.genie.profile;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ProfileDtos {

	private ProfileDtos() {
	}

	public record ProfileResponse(
			UUID userId,
			String email,
			String address,
			String city,
			String diet,
			List<String> allergens,
			BigDecimal defaultBudget,
			boolean isEvalUser,
			Instant createdAt) {

		public static ProfileResponse from(UserEntity user) {
			return new ProfileResponse(
					user.getId(),
					user.getEmail(),
					user.getAddress(),
					user.getCity(),
					user.getDiet(),
					List.copyOf(user.getAllergens()),
					user.getDefaultBudget(),
					Boolean.TRUE.equals(user.getIsEvalUser()),
					user.getCreatedAt());
		}
	}

	public record UpdateProfileRequest(
			@Size(max = 500) String address,
			@Size(max = 100) String city,
			String diet,
			List<@Size(max = 64) String> allergens,
			@DecimalMin(value = "0.0", inclusive = true) BigDecimal defaultBudget) {
	}
}
