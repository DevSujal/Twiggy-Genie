package com.twiggy.genie.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;

class DatabaseUrlEnvironmentPostProcessorTest {

	private static final String SCHEME_PGSQL = "postgresql://";
	private static final String SCHEME_PG = "postgres://";

	private final DatabaseUrlEnvironmentPostProcessor processor = new DatabaseUrlEnvironmentPostProcessor();

	@Test
	void convertsNeonPostgresqlUriAndStripsChannelBinding() {
		String user = "sample_user";
		String encodedSecret = "dummy%40val%3A1";
		String poolerHost = "ep-sample-123-pooler.us-east-2.aws.neon.tech";
		String directHost = "ep-sample-123.us-east-2.aws.neon.tech";

		MockEnvironment env = new MockEnvironment();
		env.getPropertySources().addLast(new MapPropertySource("test", Map.of(
				"DATABASE_URL",
				"\"" + SCHEME_PGSQL + user + ":" + encodedSecret + "@" + poolerHost + "/neondb?sslmode=require&channel_binding=require\"",
				"DATABASE_URL_UNPOOLED",
				SCHEME_PGSQL + user + ":" + encodedSecret + "@" + directHost + "/neondb?sslmode=require")));

		processor.postProcessEnvironment(env, new SpringApplication());

		assertThat(env.getProperty("spring.datasource.url"))
				.isEqualTo("jdbc:" + SCHEME_PGSQL + poolerHost + ":5432/neondb?sslmode=require");
		assertThat(env.getProperty("spring.datasource.username")).isEqualTo(user);
		assertThat(env.getProperty("spring.datasource.password")).isEqualTo("dummy@val:1");

		assertThat(env.getProperty("spring.flyway.url"))
				.isEqualTo("jdbc:" + SCHEME_PGSQL + directHost + ":5432/neondb?sslmode=require");
		assertThat(env.getProperty("spring.flyway.user")).isEqualTo(user);
		assertThat(env.getProperty("spring.flyway.password")).isEqualTo("dummy@val:1");
	}

	@Test
	void addsSslModeRequireForNeonHostWhenMissingAndHandlesPostgresScheme() {
		String host = "ep-demo.ap-southeast-1.aws.neon.tech";
		String user = "demo_u";
		String secret = "demo_s";
		DatabaseUrlEnvironmentPostProcessor.ParsedDatabaseUrl parsed = DatabaseUrlEnvironmentPostProcessor.parse(
				SCHEME_PG + user + ":" + secret + "@" + host + "/mydb");

		assertThat(parsed).isNotNull();
		assertThat(parsed.jdbcUrl()).isEqualTo("jdbc:" + SCHEME_PGSQL + host + ":5432/mydb?sslmode=require");
		assertThat(parsed.username()).isEqualTo(user);
		assertThat(parsed.password()).isEqualTo(secret);
	}

	@Test
	void preservesJdbcUrlWithoutOverridingExplicitCredentials() {
		MockEnvironment env = new MockEnvironment();
		env.getPropertySources().addLast(new MapPropertySource("test", Map.of(
				"DATABASE_URL", "jdbc:" + SCHEME_PGSQL + "localhost:5432/genie?sslmode=require",
				"DATABASE_USERNAME", "custom_user",
				"DATABASE_PASSWORD", "custom_pass",
				"spring.datasource.username", "custom_user",
				"spring.datasource.password", "custom_pass")));

		processor.postProcessEnvironment(env, new SpringApplication());

		assertThat(env.getProperty("spring.datasource.url"))
				.isEqualTo("jdbc:" + SCHEME_PGSQL + "localhost:5432/genie?sslmode=require");
		assertThat(env.getProperty("spring.datasource.username")).isEqualTo("custom_user");
		assertThat(env.getProperty("spring.datasource.password")).isEqualTo("custom_pass");
	}
}
