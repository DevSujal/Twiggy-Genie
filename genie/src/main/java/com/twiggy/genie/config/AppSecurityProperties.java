package com.twiggy.genie.config;

import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.security")
public class AppSecurityProperties {

	private String jwtSecret = "";
	private long jwtExpirationSeconds = 86400L;
	private String corsAllowedOrigins = "http://localhost:3000";

	public String getJwtSecret() {
		return jwtSecret;
	}

	public void setJwtSecret(String jwtSecret) {
		this.jwtSecret = jwtSecret;
	}

	public long getJwtExpirationSeconds() {
		return jwtExpirationSeconds;
	}

	public void setJwtExpirationSeconds(long jwtExpirationSeconds) {
		this.jwtExpirationSeconds = jwtExpirationSeconds;
	}

	public String getCorsAllowedOrigins() {
		return corsAllowedOrigins;
	}

	public void setCorsAllowedOrigins(String corsAllowedOrigins) {
		this.corsAllowedOrigins = corsAllowedOrigins;
	}

	public List<String> parsedCorsAllowedOrigins() {
		if (corsAllowedOrigins == null || corsAllowedOrigins.isBlank()) {
			return List.of("http://localhost:3000");
		}
		return Arrays.stream(corsAllowedOrigins.split(","))
				.map(String::trim)
				.filter(s -> !s.isEmpty())
				.toList();
	}
}
