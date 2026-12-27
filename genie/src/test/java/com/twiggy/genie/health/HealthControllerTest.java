package com.twiggy.genie.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

class HealthControllerTest {

	@Test
	void pingReturnsOkWithoutTouchingDatabase() {
		JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
		ResponseEntity<Map<String, Object>> response = new HealthController(jdbcTemplate).ping();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).containsEntry("ok", true);
		org.mockito.Mockito.verifyNoInteractions(jdbcTemplate);
	}

	@Test
	void returnsUpWithCountsWhenDatabaseIsReachable() {
		JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
		when(jdbcTemplate.queryForObject("SELECT 1", Integer.class)).thenReturn(1);
		when(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM restaurants", Integer.class)).thenReturn(120);
		when(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dishes", Integer.class)).thenReturn(3000);

		ResponseEntity<Map<String, Object>> response = new HealthController(jdbcTemplate).health();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody())
				.containsEntry("status", "UP")
				.containsEntry("database", "UP")
				.containsEntry("restaurants", 120)
				.containsEntry("dishes", 3000);
	}

	@Test
	void returns503WithoutLeakingDetailsWhenDatabaseFails() {
		JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
		when(jdbcTemplate.queryForObject("SELECT 1", Integer.class))
				.thenThrow(new DataAccessResourceFailureException("jdbc:postgresql://secret-host/db failed"));

		ResponseEntity<Map<String, Object>> response = new HealthController(jdbcTemplate).health();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
		assertThat(response.getBody())
				.containsEntry("status", "DOWN")
				.containsEntry("database", "DOWN")
				.doesNotContainKey("error");
	}
}
