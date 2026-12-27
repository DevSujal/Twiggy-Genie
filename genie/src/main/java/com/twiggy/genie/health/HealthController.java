package com.twiggy.genie.health;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {

	private static final Logger log = LoggerFactory.getLogger(HealthController.class);

	private final JdbcTemplate jdbcTemplate;

	public HealthController(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@GetMapping("/ping")
	public ResponseEntity<Map<String, Object>> ping() {
		// Lightweight DB-free liveness endpoint (safe for keep-alive cron without waking Neon)
		return ResponseEntity.ok(Map.of("ok", true));
	}

	@GetMapping("/health")
	public ResponseEntity<Map<String, Object>> health() {
		Map<String, Object> body = new LinkedHashMap<>();
		try {
			Integer check = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
			if (check == null || check != 1) {
				body.put("status", "DOWN");
				body.put("database", "DOWN");
				return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
			}
			body.put("status", "UP");
			body.put("database", "UP");
			putOptionalCount(body, "restaurants", "SELECT COUNT(*) FROM restaurants");
			putOptionalCount(body, "dishes", "SELECT COUNT(*) FROM dishes");
			return ResponseEntity.ok(body);
		} catch (DataAccessException ex) {
			String causeClass = ex.getMostSpecificCause().getClass().getSimpleName();
			String safeMessage = sanitizeError(ex.getMostSpecificCause().getMessage());
			log.warn("Database health check failed ({}): {}", causeClass, safeMessage);
			body.put("status", "DOWN");
			body.put("database", "DOWN");
			return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
		}
	}

	private static String sanitizeError(String msg) {
		if (msg == null || msg.isBlank()) {
			return "unavailable";
		}
		return msg.replaceAll("(?i)(jdbc:)?postgres(ql)?://\\S+", "<redacted-db-url>");
	}

	private void putOptionalCount(Map<String, Object> body, String key, String sql) {
		try {
			Integer count = jdbcTemplate.queryForObject(sql, Integer.class);
			body.put(key, count == null ? 0 : count);
		} catch (DataAccessException ex) {
			body.put(key, null);
		}
	}
}
