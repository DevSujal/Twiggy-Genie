package com.twiggy.genie.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;
import java.util.Map;

class DatabaseUrlEnvironmentPostProcessorTest {

	private final DatabaseUrlEnvironmentPostProcessor processor = new DatabaseUrlEnvironmentPostProcessor();

	@Test
	void convertsNeonPostgresqlUriAndStripsChannelBinding() {
		MockEnvironment env = new MockEnvironment();
		env.getPropertySources().addLast(new MapPropertySource("test", Map.of(
				"DATABASE_URL",
				"\"postgresql://app_user:p%40ss%3Aword@ep-sample-123-pooler.us-east-2.aws.neon.tech/neondb?sslmode=require&channel_binding=require\"",
				"DATABASE_URL_UNPOOLED",
				"postgresql://app_user:p%40ss%3Aword@ep-sample-123.us-east-2.aws.neon.tech/neondb?sslmode=require")));

		processor.postProcessEnvironment(env, new SpringApplication());

		assertThat(env.getProperty("spring.datasource.url"))
				.isEqualTo("jdbc:postgresql://ep-sample-123-pooler.us-east-2.aws.neon.tech:5432/neondb?sslmode=require");
		assertThat(env.getProperty("spring.datasource.username")).isEqualTo("app_user");
		assertThat(env.getProperty("spring.datasource.password")).isEqualTo("p@ss:word");

		assertThat(env.getProperty("spring.flyway.url"))
				.isEqualTo("jdbc:postgresql://ep-sample-123.us-east-2.aws.neon.tech:5432/neondb?sslmode=require");
		assertThat(env.getProperty("spring.flyway.user")).isEqualTo("app_user");
		assertThat(env.getProperty("spring.flyway.password")).isEqualTo("p@ss:word");
	}

	@Test
	void addsSslModeRequireForNeonHostWhenMissingAndHandlesPostgresScheme() {
		DatabaseUrlEnvironmentPostProcessor.ParsedDatabaseUrl parsed = DatabaseUrlEnvironmentPostProcessor.parse(
				"postgres://user:pass@ep-demo.ap-southeast-1.aws.neon.tech/mydb");

		assertThat(parsed).isNotNull();
		assertThat(parsed.jdbcUrl()).isEqualTo("jdbc:postgresql://ep-demo.ap-southeast-1.aws.neon.tech:5432/mydb?sslmode=require");
		assertThat(parsed.username()).isEqualTo("user");
		assertThat(parsed.password()).isEqualTo("pass");
	}

	@Test
	void preservesJdbcUrlWithoutOverridingExplicitCredentials() {
		MockEnvironment env = new MockEnvironment();
		env.getPropertySources().addLast(new MapPropertySource("test", Map.of(
				"DATABASE_URL", "jdbc:postgresql://localhost:5432/genie?sslmode=require",
				"DATABASE_USERNAME", "custom_user",
				"DATABASE_PASSWORD", "custom_pass",
				"spring.datasource.username", "custom_user",
				"spring.datasource.password", "custom_pass")));

		processor.postProcessEnvironment(env, new SpringApplication());

		assertThat(env.getProperty("spring.datasource.url"))
				.isEqualTo("jdbc:postgresql://localhost:5432/genie?sslmode=require");
		assertThat(env.getProperty("spring.datasource.username")).isEqualTo("custom_user");
		assertThat(env.getProperty("spring.datasource.password")).isEqualTo("custom_pass");
	}
}
