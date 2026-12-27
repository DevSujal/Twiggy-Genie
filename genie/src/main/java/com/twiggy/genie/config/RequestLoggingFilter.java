package com.twiggy.genie.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Assigns/propagates X-Request-Id via SLF4J MDC on every HTTP request and logs
 * method, path, status, and duration without logging secrets, headers, or bodies.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

	public static final String REQUEST_ID_HEADER = "X-Request-Id";
	public static final String MDC_REQUEST_ID = "requestId";
	public static final String MDC_USER_ID = "userId";

	private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);
	private static final Pattern SAFE_REQUEST_ID = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		String incomingId = request.getHeader(REQUEST_ID_HEADER);
		String requestId = resolveRequestId(incomingId);
		long startNs = System.nanoTime();

		MDC.put(MDC_REQUEST_ID, requestId);
		response.setHeader(REQUEST_ID_HEADER, requestId);
		try {
			filterChain.doFilter(request, response);
		} finally {
			long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
			int status = response.getStatus();
			String method = request.getMethod();
			String uri = request.getRequestURI();

			if (status >= 500) {
				log.error("HTTP {} {} -> {} ({}ms)", method, uri, status, durationMs);
			} else if (status >= 400) {
				log.warn("HTTP {} {} -> {} ({}ms)", method, uri, status, durationMs);
			} else {
				log.info("HTTP {} {} -> {} ({}ms)", method, uri, status, durationMs);
			}
			MDC.remove(MDC_REQUEST_ID);
			MDC.remove(MDC_USER_ID);
		}
	}

	private static String resolveRequestId(String incoming) {
		if (incoming != null) {
			String trimmed = incoming.trim();
			if (SAFE_REQUEST_ID.matcher(trimmed).matches()) {
				return trimmed;
			}
		}
		return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
	}
}
