package com.twiggy.genie.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.auth.AuthDtos.AuthResponse;
import com.twiggy.genie.auth.AuthDtos.EvalTokenRequest;
import com.twiggy.genie.auth.AuthDtos.EvalTokenResponse;
import com.twiggy.genie.auth.AuthDtos.LoginRequest;
import com.twiggy.genie.auth.AuthDtos.SignupRequest;
import com.twiggy.genie.auth.AuthExceptions.DuplicateEmailException;
import com.twiggy.genie.auth.AuthExceptions.InvalidCredentialsException;
import com.twiggy.genie.config.AppSecurityProperties;
import com.twiggy.genie.profile.UserEntity;
import com.twiggy.genie.profile.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

	private UserRepository userRepository;
	private PasswordEncoder passwordEncoder;
	private TokenService tokenService;
	private AuthService authService;

	@BeforeEach
	void setUp() {
		userRepository = mock(UserRepository.class);
		passwordEncoder = new BCryptPasswordEncoder();
		AppSecurityProperties props = new AppSecurityProperties();
		props.setJwtSecret("unit-test-secret-value-over-32-characters-long");
		tokenService = new TokenService(new ObjectMapper(), props);
		authService = new AuthService(userRepository, passwordEncoder, tokenService);

		when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));
	}

	@Test
	void signupCreatesUserWithBcryptHashAndNormalizedProfile() {
		when(userRepository.existsByEmailIgnoreCase("user@example.com")).thenReturn(false);

		AuthResponse response = authService.signup(new SignupRequest(
				"User@Example.com",
				"StrongPass123",
				"12 MG Road",
				"Nagpur",
				"Jain",
				List.of("Peanuts", "tree nuts"),
				BigDecimal.valueOf(600)));

		assertThat(response.token()).isNotBlank();
		assertThat(response.profile().email()).isEqualTo("user@example.com");
		assertThat(response.profile().diet()).isEqualTo("jain");
		assertThat(response.profile().allergens()).containsExactly("peanut", "tree_nut");
		assertThat(response.profile().isEvalUser()).isFalse();

		ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
		org.mockito.Mockito.verify(userRepository).save(captor.capture());
		assertThat(passwordEncoder.matches("StrongPass123", captor.getValue().getPasswordHash())).isTrue();
		assertThat(captor.getValue().getTokenHash()).isEqualTo(TokenService.sha256Hex(response.token()));
	}

	@Test
	void signupRejectsDuplicateEmail() {
		when(userRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);

		assertThatThrownBy(() -> authService.signup(new SignupRequest(
				"dup@example.com", "StrongPass123", null, null, "veg", List.of(), null)))
				.isInstanceOf(DuplicateEmailException.class);
	}

	@Test
	void loginSucceedsWithValidPasswordAndRejectsInvalidPassword() {
		UserEntity existing = new UserEntity(
				UUID.randomUUID(),
				"demo@example.com",
				passwordEncoder.encode("RightPassword"),
				null,
				"Home",
				"Bengaluru",
				"veg",
				List.of("dairy"),
				BigDecimal.valueOf(500),
				false,
				Instant.now());
		when(userRepository.findByEmailIgnoreCase("demo@example.com")).thenReturn(Optional.of(existing));

		AuthResponse ok = authService.login(new LoginRequest("demo@example.com", "RightPassword"));
		assertThat(tokenService.verifyToken(ok.token())).isPresent();

		assertThatThrownBy(() -> authService.login(new LoginRequest("demo@example.com", "WrongPassword")))
				.isInstanceOf(InvalidCredentialsException.class);
	}

	@Test
	void createEvalTokenCreatesIsolatedEvalUserWithNormalizedAllergens() {
		EvalTokenResponse response = authService.createEvalToken(new EvalTokenRequest(
				"veg", List.of("peanuts"), "Nagpur", BigDecimal.valueOf(500)));

		assertThat(response.token()).isNotBlank();
		var claims = tokenService.verifyToken(response.token()).orElseThrow();
		assertThat(claims.evalUser()).isTrue();

		ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
		org.mockito.Mockito.verify(userRepository).save(captor.capture());
		UserEntity saved = captor.getValue();
		assertThat(saved.getId()).isEqualTo(claims.userId());
		assertThat(saved.getIsEvalUser()).isTrue();
		assertThat(saved.getDiet()).isEqualTo("veg");
		assertThat(saved.getAllergens()).containsExactly("peanut");
		assertThat(saved.getCity()).isEqualTo("Nagpur");
		assertThat(saved.getDefaultBudget()).isEqualByComparingTo("500");
		assertThat(saved.getTokenHash()).isEqualTo(TokenService.sha256Hex(response.token()));
	}
}
