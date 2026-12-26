package com.twiggy.genie.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.config.AppSecurityProperties;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TokenServiceTest {

	private static final String TEST_SECRET = "test-jwt-secret-key-at-least-32-chars-long!!";

	private TokenService newService(long expirationSeconds) {
		AppSecurityProperties props = new AppSecurityProperties();
		props.setJwtSecret(TEST_SECRET);
		props.setJwtExpirationSeconds(expirationSeconds);
		return new TokenService(new ObjectMapper(), props);
	}

	@Test
	void issuesAndVerifiesValidJwtToken() {
		TokenService service = newService(3600);
		UUID userId = UUID.randomUUID();

		String token = service.issueToken(userId, true);
		Optional<TokenService.TokenClaims> claims = service.verifyToken(token);

		assertThat(claims).isPresent();
		assertThat(claims.get().userId()).isEqualTo(userId);
		assertThat(claims.get().evalUser()).isTrue();
		assertThat(claims.get().expiresAt()).isAfter(Instant.now());
	}

	@Test
	void rejectsTamperedTokenAndWrongKey() {
		TokenService service = newService(3600);
		String token = service.issueToken(UUID.randomUUID(), false);
		String[] parts = token.split("\\.");

		// Tamper with payload
		String forgedPayload = Base64.getUrlEncoder().withoutPadding()
				.encodeToString(("{\"sub\":\"" + UUID.randomUUID() + "\",\"exp\":" + (Instant.now().getEpochSecond() + 3600) + "}")
						.getBytes(StandardCharsets.UTF_8));
		assertThat(service.verifyToken(parts[0] + "." + forgedPayload + "." + parts[2])).isEmpty();

		// Different signing key
		AppSecurityProperties otherProps = new AppSecurityProperties();
		otherProps.setJwtSecret("another-totally-different-secret-key-32-chars!");
		TokenService otherService = new TokenService(new ObjectMapper(), otherProps);
		assertThat(otherService.verifyToken(token)).isEmpty();
	}

	@Test
	void rejectsMalformedAndNoneAlgorithmTokens() {
		TokenService service = newService(3600);
		String noneHeader = Base64.getUrlEncoder().withoutPadding()
				.encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
		String payload = Base64.getUrlEncoder().withoutPadding()
				.encodeToString(("{\"sub\":\"" + UUID.randomUUID() + "\",\"exp\":" + (Instant.now().getEpochSecond() + 3600) + "}")
						.getBytes(StandardCharsets.UTF_8));

		assertThat(service.verifyToken("not-a-jwt")).isEmpty();
		assertThat(service.verifyToken(noneHeader + "." + payload + ".")).isEmpty();
		assertThat(service.verifyToken("")).isEmpty();
	}

	@Test
	void rejectsTooShortConfiguredSecret() {
		AppSecurityProperties props = new AppSecurityProperties();
		props.setJwtSecret("too-short");
		assertThatThrownBy(() -> new TokenService(new ObjectMapper(), props))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("32");
	}
}
