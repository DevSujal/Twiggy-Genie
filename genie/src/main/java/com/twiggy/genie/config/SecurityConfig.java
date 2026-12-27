package com.twiggy.genie.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(AppSecurityProperties.class)
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(
			HttpSecurity http,
			BearerAuthFilter bearerAuthFilter,
			CorsConfigurationSource corsConfigurationSource,
			ObjectMapper objectMapper) throws Exception {
		return http
				.csrf(AbstractHttpConfigurer::disable)
				.cors(cors -> cors.configurationSource(corsConfigurationSource))
				.sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.httpBasic(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.authorizeHttpRequests(auth -> auth
						// Permit async completion/error dispatches (required for SseEmitter after initial REQUEST auth)
						.dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
						.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/health", "/api/ping").permitAll()
						.requestMatchers(HttpMethod.POST, "/api/auth/signup", "/api/auth/login", "/api/eval/token").permitAll()
						.anyRequest().authenticated())
				.exceptionHandling(ex -> ex
						.authenticationEntryPoint((req, res, authEx) -> {
							res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
							res.setContentType(MediaType.APPLICATION_JSON_VALUE);
							objectMapper.writeValue(res.getWriter(), Map.of(
									"status", 401,
									"error", "UNAUTHORIZED",
									"message", "Missing or invalid bearer token."));
						})
						.accessDeniedHandler((req, res, deniedEx) -> {
							res.setStatus(HttpServletResponse.SC_FORBIDDEN);
							res.setContentType(MediaType.APPLICATION_JSON_VALUE);
							objectMapper.writeValue(res.getWriter(), Map.of(
									"status", 403,
									"error", "FORBIDDEN",
									"message", "Access denied."));
						}))
				.addFilterBefore(bearerAuthFilter, UsernamePasswordAuthenticationFilter.class)
				.build();
	}

	@Bean
	public CorsConfigurationSource corsConfigurationSource(AppSecurityProperties properties) {
		CorsConfiguration config = new CorsConfiguration();
		List<String> origins = properties.parsedCorsAllowedOrigins();
		config.setAllowedOriginPatterns(origins);
		config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Mcp-Session-Id", "Last-Event-ID"));
		config.setExposedHeaders(List.of("Mcp-Session-Id"));
		config.setAllowCredentials(!origins.contains("*"));
		config.setMaxAge(3600L);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", config);
		return source;
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}
}
