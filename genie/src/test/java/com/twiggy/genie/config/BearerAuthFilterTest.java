package com.twiggy.genie.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.auth.AuthenticatedUser;
import com.twiggy.genie.auth.TokenService;
import com.twiggy.genie.profile.UserEntity;
import com.twiggy.genie.profile.UserRepository;
import jakarta.servlet.FilterChain;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class BearerAuthFilterTest {

	private TokenService tokenService;
	private UserRepository userRepository;
	private BearerAuthFilter filter;

	@BeforeEach
	void setUp() {
		AppSecurityProperties props = new AppSecurityProperties();
		props.setJwtSecret("filter-test-secret-key-at-least-32-characters!");
		ObjectMapper mapper = new ObjectMapper();
		tokenService = new TokenService(mapper, props);
		userRepository = mock(UserRepository.class);
		filter = new BearerAuthFilter(tokenService, userRepository, mapper);
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void bindsAuthenticatedUserWhenEvalBearerTokenMatches() throws Exception {
		UUID userId = UUID.randomUUID();
		String token = tokenService.issueToken(userId, true);
		UserEntity evalUser = new UserEntity(
				userId, null, null, TokenService.sha256Hex(token),
				null, "Nagpur", "veg", List.of("peanut"), BigDecimal.valueOf(500), true, Instant.now());
		when(userRepository.findById(userId)).thenReturn(Optional.of(evalUser));

		MockHttpServletRequest req = new MockHttpServletRequest();
		req.addHeader("Authorization", "Bearer " + token);
		MockHttpServletResponse res = new MockHttpServletResponse();
		FilterChain chain = mock(FilterChain.class);

		filter.doFilter(req, res, chain);

		assertThat(res.getStatus()).isEqualTo(200);
		Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
		assertThat(principal).isEqualTo(new AuthenticatedUser(userId, null, true));
		org.mockito.Mockito.verify(chain).doFilter(req, res);
	}

	@Test
	void rejectsEvalTokenWhenHashDoesNotMatch() throws Exception {
		UUID userId = UUID.randomUUID();
		String token = tokenService.issueToken(userId, true);
		UserEntity evalUser = new UserEntity(
				userId, null, null, "different-hash",
				null, "Nagpur", "veg", List.of(), null, true, Instant.now());
		when(userRepository.findById(userId)).thenReturn(Optional.of(evalUser));

		MockHttpServletRequest req = new MockHttpServletRequest();
		req.addHeader("Authorization", "Bearer " + token);
		MockHttpServletResponse res = new MockHttpServletResponse();
		FilterChain chain = mock(FilterChain.class);

		filter.doFilter(req, res, chain);

		assertThat(res.getStatus()).isEqualTo(401);
		assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
		org.mockito.Mockito.verifyNoInteractions(chain);
	}

	@Test
	void rejectsNonBearerScheme() throws Exception {
		MockHttpServletRequest req = new MockHttpServletRequest();
		req.addHeader("Authorization", "Basic abc123");
		MockHttpServletResponse res = new MockHttpServletResponse();
		FilterChain chain = mock(FilterChain.class);

		filter.doFilter(req, res, chain);

		assertThat(res.getStatus()).isEqualTo(401);
		org.mockito.Mockito.verifyNoInteractions(chain);
	}
}
