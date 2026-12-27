package com.twiggy.genie.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.auth.AuthenticatedUser;
import com.twiggy.genie.auth.TokenService;
import com.twiggy.genie.auth.TokenService.TokenClaims;
import com.twiggy.genie.profile.UserEntity;
import com.twiggy.genie.profile.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Resolves Authorization: Bearer <token> on every request and binds the
 * verified AuthenticatedUser principal to Spring SecurityContext.
 */
@Component
public class BearerAuthFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(BearerAuthFilter.class);
	private static final String BEARER_PREFIX = "Bearer ";

	private final TokenService tokenService;
	private final UserRepository userRepository;
	private final ObjectMapper objectMapper;

	public BearerAuthFilter(
			TokenService tokenService,
			UserRepository userRepository,
			ObjectMapper objectMapper) {
		this.tokenService = tokenService;
		this.userRepository = userRepository;
		this.objectMapper = objectMapper;
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header == null || header.isBlank()) {
			filterChain.doFilter(request, response);
			return;
		}
		if (!header.startsWith(BEARER_PREFIX)) {
			writeUnauthorized(response, "Authorization header must use Bearer scheme.");
			return;
		}

		String token = header.substring(BEARER_PREFIX.length()).trim();
		Optional<TokenClaims> claimsOpt = tokenService.verifyToken(token);
		if (claimsOpt.isEmpty()) {
			writeUnauthorized(response, "Invalid or expired bearer token.");
			return;
		}

		TokenClaims claims = claimsOpt.get();
		Optional<UserEntity> userOpt = userRepository.findById(claims.userId());
		if (userOpt.isEmpty()) {
			writeUnauthorized(response, "User associated with bearer token does not exist.");
			return;
		}

		UserEntity user = userOpt.get();
		if (Boolean.TRUE.equals(user.getIsEvalUser())) {
			String tokenHash = TokenService.sha256Hex(token);
			if (!TokenService.constantTimeEquals(tokenHash, user.getTokenHash())) {
				writeUnauthorized(response, "Eval bearer token is not valid for this user.");
				return;
			}
		}

		AuthenticatedUser principal = new AuthenticatedUser(
				user.getId(),
				user.getEmail(),
				Boolean.TRUE.equals(user.getIsEvalUser()));
		MDC.put(RequestLoggingFilter.MDC_USER_ID, user.getId().toString());
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
				principal, null, List.of());
		SecurityContextHolder.getContext().setAuthentication(auth);

		filterChain.doFilter(request, response);
	}

	private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
		log.warn("Rejected bearer auth: {}", message);
		SecurityContextHolder.clearContext();
		response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		objectMapper.writeValue(response.getWriter(), Map.of(
				"status", 401,
				"error", "UNAUTHORIZED",
				"message", message));
	}
}
