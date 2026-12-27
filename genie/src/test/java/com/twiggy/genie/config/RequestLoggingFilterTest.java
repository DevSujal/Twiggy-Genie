package com.twiggy.genie.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestLoggingFilterTest {

	private final RequestLoggingFilter filter = new RequestLoggingFilter();

	@Test
	void generatesRequestIdSetsMdcAndClearsAfterRequest() throws Exception {
		MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/health");
		MockHttpServletResponse res = new MockHttpServletResponse();
		String[] capturedMdc = new String[1];

		FilterChain chain = (request, response) -> {
			capturedMdc[0] = MDC.get(RequestLoggingFilter.MDC_REQUEST_ID);
			MDC.put(RequestLoggingFilter.MDC_USER_ID, "user-123");
		};

		filter.doFilter(req, res, chain);

		String headerId = res.getHeader(RequestLoggingFilter.REQUEST_ID_HEADER);
		assertThat(headerId).isNotBlank().hasSize(12);
		assertThat(capturedMdc[0]).isEqualTo(headerId);
		assertThat(MDC.get(RequestLoggingFilter.MDC_REQUEST_ID)).isNull();
		assertThat(MDC.get(RequestLoggingFilter.MDC_USER_ID)).isNull();
	}

	@Test
	void preservesSafeIncomingRequestIdAndReplacesUnsafeHeader() throws Exception {
		MockHttpServletRequest safeReq = new MockHttpServletRequest("POST", "/mcp");
		safeReq.addHeader(RequestLoggingFilter.REQUEST_ID_HEADER, "eval-req_01.a");
		MockHttpServletResponse safeRes = new MockHttpServletResponse();
		filter.doFilter(safeReq, safeRes, (r, s) -> {});
		assertThat(safeRes.getHeader(RequestLoggingFilter.REQUEST_ID_HEADER)).isEqualTo("eval-req_01.a");

		MockHttpServletRequest unsafeReq = new MockHttpServletRequest("POST", "/mcp");
		unsafeReq.addHeader(RequestLoggingFilter.REQUEST_ID_HEADER, "bad\nlog-injection");
		MockHttpServletResponse unsafeRes = new MockHttpServletResponse();
		filter.doFilter(unsafeReq, unsafeRes, (r, s) -> {});
		String generated = unsafeRes.getHeader(RequestLoggingFilter.REQUEST_ID_HEADER);
		assertThat(generated).isNotBlank().doesNotContain("\n").hasSize(12);
	}
}
