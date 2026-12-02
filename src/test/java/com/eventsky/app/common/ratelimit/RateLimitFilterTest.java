package com.eventsky.app.common.ratelimit;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.eventsky.app.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class RateLimitFilterTest {

	private final HandlerExceptionResolver resolver = mock(HandlerExceptionResolver.class);
	private final RateLimiter limiter = new RateLimiter(Clock.fixed(Instant.parse("2026-12-02T10:00:00Z"), ZoneOffset.UTC));

	/** public search 2, auth 1, default 3 per minute, with the clock frozen so no token refills during a test. */
	private final RateLimitFilter filter = new RateLimitFilter(limiter, new RateLimitProperty(true, 2, 1, 3), resolver);

	private final ListAppender<ILoggingEvent> logAppender = new ListAppender<>();
	private final Logger filterLogger = (Logger) LoggerFactory.getLogger(RateLimitFilter.class);

	@BeforeEach
	void attachLogAppender() {
		logAppender.start();
		filterLogger.addAppender(logAppender);
	}

	@AfterEach
	void clearSecurityContextAndLogAppender() {
		SecurityContextHolder.clearContext();
		filterLogger.detachAppender(logAppender);
		logAppender.stop();
	}

	private static MockHttpServletRequest request(String method, String path, String remoteAddr) {
		MockHttpServletRequest request = new MockHttpServletRequest(method, path);
		request.setRemoteAddr(remoteAddr);
		return request;
	}

	/** Returns true when the request reached the controller, false when it was rejected with 429. */
	private boolean pass(RateLimitFilter target, MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
		MockFilterChain chain = new MockFilterChain();
		target.doFilter(request, response, chain);
		return chain.getRequest() != null;
	}

	private boolean pass(MockHttpServletRequest request) throws Exception {
		return pass(filter, request, new MockHttpServletResponse());
	}

	@Test
	void limitPublicSearchPerIpAndKeepOtherIpsIndependent() throws Exception {
		assertThat(pass(request("GET", "/api/v1/events", "10.0.0.1"))).isTrue();
		assertThat(pass(request("GET", "/api/v1/events", "10.0.0.1"))).isTrue();
		assertThat(pass(request("GET", "/api/v1/events", "10.0.0.1"))).isFalse();

		assertThat(pass(request("GET", "/api/v1/events", "10.0.0.2"))).isTrue();
	}

	@Test
	void shareOnePublicSearchCounterAcrossEventsAndCategories() throws Exception {
		assertThat(pass(request("GET", "/api/v1/events", "10.0.0.1"))).isTrue();
		assertThat(pass(request("GET", "/api/v1/categories", "10.0.0.1"))).isTrue();
		assertThat(pass(request("GET", "/api/v1/events/summit-2026", "10.0.0.1"))).isFalse();
	}

	@Test
	void limitAuthPerIpAcrossEveryAuthPath() throws Exception {
		assertThat(pass(request("POST", "/api/v1/auth/login", "10.0.0.1"))).isTrue();
		assertThat(pass(request("POST", "/api/v1/auth/register", "10.0.0.1"))).isFalse();
	}

	@Test
	void keepACounterPerCategory() throws Exception {
		assertThat(pass(request("POST", "/api/v1/auth/login", "10.0.0.1"))).isTrue();
		assertThat(pass(request("POST", "/api/v1/auth/login", "10.0.0.1"))).isFalse();

		assertThat(pass(request("GET", "/api/v1/events", "10.0.0.1"))).isTrue();
		assertThat(pass(request("GET", "/api/v1/orders/1", "10.0.0.1"))).isTrue();
	}

	@Test
	void treatAWriteToEventsAsTheDefaultCategoryNotPublicSearch() throws Exception {
		for (int i = 0; i < 3; i++) {
			assertThat(pass(request("POST", "/api/v1/events", "10.0.0.1"))).as("POST " + i).isTrue();
		}
		assertThat(pass(request("POST", "/api/v1/events", "10.0.0.1"))).isFalse();

		assertThat(pass(request("GET", "/api/v1/events", "10.0.0.1"))).isTrue();
	}

	@Test
	void limitTheDefaultCategoryPerLoggedInUserAcrossIps() throws Exception {
		login("somchai");
		assertThat(pass(request("GET", "/api/v1/orders/1", "10.0.0.1"))).isTrue();
		assertThat(pass(request("GET", "/api/v1/orders/2", "10.0.0.2"))).isTrue();
		assertThat(pass(request("GET", "/api/v1/orders/3", "10.0.0.3"))).isTrue();
		assertThat(pass(request("GET", "/api/v1/orders/4", "10.0.0.4"))).isFalse();

		login("somying");
		assertThat(pass(request("GET", "/api/v1/orders/1", "10.0.0.1"))).isTrue();
	}

	@Test
	void limitTheDefaultCategoryPerIpForAnAnonymousCaller() throws Exception {
		SecurityContextHolder.getContext().setAuthentication(
				new AnonymousAuthenticationToken("key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));

		for (int i = 0; i < 3; i++) {
			assertThat(pass(request("GET", "/api/v1/orders/1", "10.0.0.1"))).isTrue();
		}
		assertThat(pass(request("GET", "/api/v1/orders/1", "10.0.0.1"))).isFalse();
		assertThat(pass(request("GET", "/api/v1/orders/1", "10.0.0.2"))).isTrue();
	}

	@Test
	void countByTheSocketAddressAndIgnoreForwardedHeaderTheClientCanSet() throws Exception {
		for (int i = 0; i < 3; i++) {
			MockHttpServletRequest request = request("GET", "/api/v1/events", "10.0.0.1");
			request.addHeader("X-Forwarded-For", "203.0.113." + i);

			boolean reached = pass(request);

			assertThat(reached).as("request " + i).isEqualTo(i < 2);
		}
	}

	@Test
	void reportTheLimitAndWhatIsLeftOnAnAllowedRequest() throws Exception {
		MockHttpServletResponse first = new MockHttpServletResponse();
		MockHttpServletResponse second = new MockHttpServletResponse();

		pass(filter, request("GET", "/api/v1/events", "10.0.0.1"), first);
		pass(filter, request("GET", "/api/v1/events", "10.0.0.1"), second);

		assertThat(first.getHeader("X-RateLimit-Limit")).isEqualTo("2");
		assertThat(first.getHeader("X-RateLimit-Remaining")).isEqualTo("1");
		assertThat(second.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
		assertThat(first.getHeader("Retry-After")).isNull();
	}

	@Test
	void rejectWith429AndRetryAfterThroughTheExceptionResolverWithoutCallingTheController() throws Exception {
		pass(request("GET", "/api/v1/events", "10.0.0.1"));
		pass(request("GET", "/api/v1/events", "10.0.0.1"));
		MockHttpServletResponse response = new MockHttpServletResponse();
		MockFilterChain chain = new MockFilterChain();

		filter.doFilter(request("GET", "/api/v1/events", "10.0.0.1"), response, chain);

		assertThat(chain.getRequest()).isNull();
		assertThat(response.getHeader("X-RateLimit-Limit")).isEqualTo("2");
		assertThat(response.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
		assertThat(Long.parseLong(response.getHeader("Retry-After"))).isGreaterThanOrEqualTo(1);
		ArgumentCaptor<Exception> captor = ArgumentCaptor.forClass(Exception.class);
		verify(resolver).resolveException(any(), any(), isNull(), captor.capture());
		assertThat(captor.getValue()).isInstanceOfSatisfying(BusinessException.class, ex -> {
			assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
			assertThat(ex.getCode()).isEqualTo("RATE_LIMITED");
			assertThat(ex.getMessage()).contains("retry after");
		});
	}

	@Test
	void logOnlyTheFirstRejectionOfAStreakWithTheKeyAndTheLimit() throws Exception {
		for (int i = 0; i < 5; i++) {
			pass(request("GET", "/api/v1/events", "10.0.0.1"));
		}

		assertThat(logAppender.list).singleElement().satisfies(event -> {
			assertThat(event.getLevel()).isEqualTo(Level.WARN);
			assertThat(event.getFormattedMessage()).contains("PUBLIC_SEARCH:ip:10.0.0.1", "limit=2/min");
		});
	}

	@Test
	void doNotLogWhileRequestsAreAllowed() throws Exception {
		pass(request("GET", "/api/v1/events", "10.0.0.1"));
		pass(request("GET", "/api/v1/events", "10.0.0.1"));

		assertThat(logAppender.list).isEmpty();
	}

	@Test
	void answer429WithSendErrorWhenTheResolverCannotRenderTheError() throws Exception {
		pass(request("GET", "/api/v1/events", "10.0.0.1"));
		pass(request("GET", "/api/v1/events", "10.0.0.1"));
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request("GET", "/api/v1/events", "10.0.0.1"), response, new MockFilterChain());

		assertThat(response.getStatus()).isEqualTo(429);
	}

	@Test
	void neverLimitHealthChecksSwaggerAndApiDocs() throws Exception {
		for (String path : new String[] {"/actuator", "/actuator/health", "/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs",
				"/v3/api-docs/swagger-config"}) {
			for (int i = 0; i < 10; i++) {
				MockHttpServletResponse response = new MockHttpServletResponse();

				boolean reached = pass(filter, request("GET", path, "10.0.0.1"), response);

				assertThat(reached).as(path + " " + i).isTrue();
				assertThat(response.getHeader("X-RateLimit-Limit")).isNull();
			}
		}
		verify(resolver, never()).resolveException(any(), any(), any(), any());
	}

	@Test
	void stillLimitAPathThatOnlyStartsWithAnExcludedName() throws Exception {
		for (String path : new String[] {"/actuator-admin", "/swagger-ui-export", "/v3/api-docs-private"}) {
			for (int i = 0; i < 3; i++) {
				assertThat(pass(request("GET", path, "10.0.0." + path.length()))).as(path + " " + i).isTrue();
			}
			assertThat(pass(request("GET", path, "10.0.0." + path.length()))).as(path + " over the limit").isFalse();
		}
	}

	@Test
	void passEverythingWhenRateLimitIsDisabled() throws Exception {
		RateLimitFilter disabled = new RateLimitFilter(limiter, new RateLimitProperty(false, 1, 1, 1), resolver);

		for (int i = 0; i < 10; i++) {
			assertThat(pass(disabled, request("POST", "/api/v1/auth/login", "10.0.0.1"), new MockHttpServletResponse())).isTrue();
		}
	}

	private static void login(String username) {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(username, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
	}
}
