package com.eventsky.app.common.ratelimit;

import com.eventsky.app.common.constants.TraceConstant;
import com.eventsky.app.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.mvc.method.annotation.ExceptionHandlerExceptionResolver;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Uses the real exception resolver with the real GlobalExceptionHandler, so it proves the 429 body is an ApiResponse.
 */
class RateLimitResponseTest {

	private AnnotationConfigApplicationContext context;
	private RateLimitFilter filter;

	@BeforeEach
	void setUp() {
		context = new AnnotationConfigApplicationContext(GlobalExceptionHandler.class);
		ExceptionHandlerExceptionResolver resolver = new ExceptionHandlerExceptionResolver();
		resolver.setApplicationContext(context);
		resolver.setMessageConverters(List.of(new JacksonJsonHttpMessageConverter()));
		resolver.afterPropertiesSet();
		filter = new RateLimitFilter(new RateLimiter(Clock.fixed(Instant.parse("2026-12-02T10:00:00Z"), ZoneOffset.UTC)),
				new RateLimitProperty(true, 60, 1, 300), resolver);
	}

	@AfterEach
	void tearDown() {
		MDC.clear();
		context.close();
	}

	private MockHttpServletRequest login(String accept) {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
		request.setRemoteAddr("10.0.0.1");
		if (accept != null) {
			request.addHeader("Accept", accept);
		}
		return request;
	}

	@Test
	void renderTheRejectionAsAnApiResponseWithRetryAfterAndTraceId() throws Exception {
		MDC.put(TraceConstant.MDC_KEY, "trace-429");
		filter.doFilter(login(null), new MockHttpServletResponse(), new MockFilterChain());
		MockHttpServletResponse rejected = new MockHttpServletResponse();
		MockFilterChain chain = new MockFilterChain();

		filter.doFilter(login(null), rejected, chain);

		assertThat(chain.getRequest()).isNull();
		assertThat(rejected.getStatus()).isEqualTo(429);
		assertThat(rejected.getContentType()).startsWith("application/json");
		assertThat(rejected.getContentAsString()).contains("\"success\":false", "\"code\":\"RATE_LIMITED\"",
				"retry after 60 seconds");
		assertThat(rejected.getContentAsString()).doesNotContain("traceId");
		assertThat(rejected.getHeader("Retry-After")).isEqualTo("60");
		assertThat(rejected.getHeader("X-RateLimit-Limit")).isEqualTo("1");
		assertThat(rejected.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
	}

	@Test
	void stillAnswer429WhenTheClientAcceptsOnlyATypeTheBodyCannotBeWrittenAs() throws Exception {
		filter.doFilter(login(null), new MockHttpServletResponse(), new MockFilterChain());
		MockHttpServletResponse rejected = new MockHttpServletResponse();

		filter.doFilter(login("image/png"), rejected, new MockFilterChain());

		assertThat(rejected.getStatus()).isEqualTo(429);
	}
}
