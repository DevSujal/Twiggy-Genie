package com.twiggy.genie.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Normalizes Neon/Postgres URI connection strings (postgresql://user:pass@host/db?sslmode=require)
 * into JDBC properties before DataSource and Flyway auto-configuration run.
 * Also routes DATABASE_URL_UNPOOLED to Flyway when provided.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

	private static final String PROPERTY_SOURCE_NAME = "normalizedDatabaseUrls";

	@Override
	public int getOrder() {
		// Run after ConfigDataEnvironmentPostProcessor so .env imports are already loaded
		return Ordered.LOWEST_PRECEDENCE;
	}

	@Override
	public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
		Map<String, Object> overrides = new LinkedHashMap<>();

		String rawUrl = firstNonBlank(
				environment.getProperty("DATABASE_URL"),
				environment.getProperty("spring.datasource.url"));
		if (rawUrl != null) {
			ParsedDatabaseUrl parsed = parse(rawUrl);
			if (parsed != null) {
				overrides.put("spring.datasource.url", parsed.jdbcUrl());
				String explicitUser = trimToNull(stripQuotes(environment.getProperty("DATABASE_USERNAME")));
				String explicitPassword = trimToNull(stripQuotes(environment.getProperty("DATABASE_PASSWORD")));
				if (explicitUser == null && parsed.username() != null) {
					overrides.put("spring.datasource.username", parsed.username());
				}
				if (explicitPassword == null && parsed.password() != null) {
					overrides.put("spring.datasource.password", parsed.password());
				}
			}
		}

		String rawUnpooledUrl = trimToNull(stripQuotes(environment.getProperty("DATABASE_URL_UNPOOLED")));
		if (rawUnpooledUrl != null) {
			ParsedDatabaseUrl parsed = parse(rawUnpooledUrl);
			if (parsed != null) {
				overrides.put("spring.flyway.url", parsed.jdbcUrl());
				if (parsed.username() != null) {
					overrides.put("spring.flyway.user", parsed.username());
				}
				if (parsed.password() != null) {
					overrides.put("spring.flyway.password", parsed.password());
				}
			}
		}

		if (!overrides.isEmpty()) {
			environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, overrides));
		}
	}

	static ParsedDatabaseUrl parse(String raw) {
		String value = trimToNull(stripQuotes(raw));
		if (value == null) {
			return null;
		}
		if (value.startsWith("jdbc:")) {
			return new ParsedDatabaseUrl(value, null, null);
		}
		String lower = value.toLowerCase(Locale.ROOT);
		if (!lower.startsWith("postgres://") && !lower.startsWith("postgresql://")) {
			return null;
		}

		URI uri = URI.create(value);
		String host = uri.getHost();
		if (host == null || host.isBlank()) {
			throw new IllegalArgumentException("DATABASE_URL is missing host");
		}
		int port = uri.getPort() > 0 ? uri.getPort() : 5432;
		String path = (uri.getRawPath() == null || uri.getRawPath().isBlank()) ? "/" : uri.getRawPath();

		String username = null;
		String password = null;
		String rawUserInfo = uri.getRawUserInfo();
		if (rawUserInfo != null && !rawUserInfo.isEmpty()) {
			int sep = rawUserInfo.indexOf(':');
			if (sep >= 0) {
				username = decode(rawUserInfo.substring(0, sep));
				password = decode(rawUserInfo.substring(sep + 1));
			} else {
				username = decode(rawUserInfo);
			}
		}

		List<String> queryParams = new ArrayList<>();
		boolean hasSslMode = false;
		String rawQuery = uri.getRawQuery();
		if (rawQuery != null && !rawQuery.isBlank()) {
			for (String pair : rawQuery.split("&")) {
				if (pair.isBlank()) {
					continue;
				}
				int eq = pair.indexOf('=');
				String key = (eq >= 0 ? pair.substring(0, eq) : pair).trim().toLowerCase(Locale.ROOT);
				if (key.equals("channel_binding")) {
					// pgjdbc rejects libpq-style channel_binding query param
					continue;
				}
				if (key.equals("sslmode")) {
					hasSslMode = true;
				}
				queryParams.add(pair);
			}
		}
		if (!hasSslMode && host.toLowerCase(Locale.ROOT).endsWith(".neon.tech")) {
			queryParams.add("sslmode=require");
		}

		StringBuilder jdbc = new StringBuilder();
		jdbc.append("jdbc:postgresql://").append(host).append(':').append(port).append(path);
		if (!queryParams.isEmpty()) {
			jdbc.append('?').append(String.join("&", queryParams));
		}
		return new ParsedDatabaseUrl(jdbc.toString(), username, password);
	}

	private static String decode(String encoded) {
		return URLDecoder.decode(encoded, StandardCharsets.UTF_8);
	}

	private static String firstNonBlank(String... values) {
		for (String v : values) {
			String cleaned = trimToNull(stripQuotes(v));
			if (cleaned != null) {
				return cleaned;
			}
		}
		return null;
	}

	private static String stripQuotes(String value) {
		if (value == null) {
			return null;
		}
		String s = value.trim();
		if (s.length() >= 2) {
			char first = s.charAt(0);
			char last = s.charAt(s.length() - 1);
			if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
				return s.substring(1, s.length() - 1);
			}
		}
		return s;
	}

	private static String trimToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

	record ParsedDatabaseUrl(String jdbcUrl, String username, String password) {
	}
}
