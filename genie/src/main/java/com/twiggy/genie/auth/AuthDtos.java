package com.twiggy.genie.auth;

import com.twiggy.genie.profile.ProfileDtos.ProfileResponse;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class AuthDtos {

	private AuthDtos() {
	}

	public record SignupRequest(
			@NotBlank @Email @Size(max = 255) String email,
			@NotBlank @Size(min = 6, max = 128) String password,
			@Size(max = 500) String address,
			@Size(max = 100) String city,
			String diet,
			List<@Size(max = 64) String> allergens,
			@DecimalMin(value = "0.0", inclusive = true) BigDecimal defaultBudget) {
	}

	public record LoginRequest(
			@NotBlank @Email @Size(max = 255) String email,
			@NotBlank @Size(max = 128) String password) {
	}

	public record AuthResponse(
			String token,
			UUID userId,
			ProfileResponse profile) {
	}

	public record EvalTokenRequest(
			String diet,
			List<@Size(max = 64) String> allergens,
			@Size(max = 100) String city,
			@DecimalMin(value = "0.0", inclusive = true) BigDecimal budget) {
	}

	public record EvalTokenResponse(String token) {
	}
}
