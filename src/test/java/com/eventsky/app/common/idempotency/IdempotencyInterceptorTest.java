package com.eventsky.app.common.idempotency;

import com.eventsky.app.common.exception.BaseException;
import com.eventsky.app.common.response.ApiErrorDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class IdempotencyInterceptorTest {

	private static final String KEY = "6b1f2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d";
	private static final String BODY = "{\"a\":1}";

	private final IdempotencyService service = mock(IdempotencyService.class);
	private final IdempotencyInterceptor interceptor = new IdempotencyInterceptor(service);

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	static class ProbeController {

		@Idempotent
		public void create() {
		}

		public void list() {
		}
	}

	private static HandlerMethod handler(String methodName) throws NoSuchMethodException {
		return new HandlerMethod(new ProbeController(), ProbeController.class.getMethod(methodName));
	}

	private static MockHttpServletRequest rawRequest(String key) {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/orders");
		if (key != null) {
			request.addHeader("Idempotency-Key", key);
		}
		return request;
	}

	private static CachedBodyRequest wrapped(MockHttpServletRequest request) {
		return new CachedBodyRequest(request, BODY.getBytes(StandardCharsets.UTF_8));
	}

	private static String sha256Hex(String text) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void ignoreHandlerWithoutIdempotentAnnotation() throws Exception {
		boolean proceed = interceptor.preHandle(rawRequest(null), new MockHttpServletResponse(), handler("list"));

		assertThat(proceed).isTrue();
		verifyNoInteractions(service);
	}

	@Test
	void ignoreHandlerThatIsNotAControllerMethod() throws Exception {
		boolean proceed = interceptor.preHandle(rawRequest(null), new MockHttpServletResponse(), new Object());

		assertThat(proceed).isTrue();
		verifyNoInteractions(service);
	}

	@Test
	void rejectMissingHeaderWith400() {
		assertThatThrownBy(() -> interceptor.preHandle(rawRequest(null), new MockHttpServletResponse(), handler("create")))
				.isInstanceOfSatisfying(BaseException.class, ex -> {
					assertThat(ex.getCode()).isEqualTo("VALIDATION_ERROR");
					assertThat(ex.getDetail()).containsExactly(new ApiErrorDetail("Idempotency-Key", "is required"));
				});
		verifyNoInteractions(service);
	}

	@Test
	void rejectHeaderThatIsNotACanonicalUuid() {
		for (String invalid : new String[] {"abc", "1-1-1-1-1", KEY + "0"}) {
			assertThatThrownBy(() -> interceptor.preHandle(rawRequest(invalid), new MockHttpServletResponse(), handler("create")))
					.isInstanceOfSatisfying(BaseException.class,
							ex -> assertThat(ex.getDetail()).containsExactly(new ApiErrorDetail("Idempotency-Key", "must be a UUID")));
		}
		verifyNoInteractions(service);
	}

	@Test
	void failFastWhenTheFilterDidNotWrapTheRequest() {
		assertThatThrownBy(() -> interceptor.preHandle(rawRequest(KEY), new MockHttpServletResponse(), handler("create")))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("IdempotencyFilter");
	}

	@Test
	void rejectNonJsonBodyWith415WhenTheFilterSkippedIt() {
		MockHttpServletRequest request = rawRequest(KEY);
		request.setContentType("multipart/form-data; boundary=x");

		assertThatThrownBy(() -> interceptor.preHandle(request, new MockHttpServletResponse(), handler("create")))
				.isInstanceOfSatisfying(BaseException.class, ex -> {
					assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
					assertThat(ex.getCode()).isEqualTo("UNSUPPORTED_MEDIA_TYPE");
				});
		verifyNoInteractions(service);
	}

	@Test
	void treatTheSameUuidInDifferentCaseAsTheSameKey() throws Exception {
		when(service.begin(any(), any())).thenReturn(Optional.empty());

		interceptor.preHandle(wrapped(rawRequest(KEY.toUpperCase())), new ContentCachingResponseWrapper(new MockHttpServletResponse()),
				handler("create"));

		verify(service).begin(eq(new IdempotencyKeyRef("", "POST", "/api/v1/orders", KEY)), any());
	}

	@Test
	void claimNewKeyHashTheBodyAndProceed() throws Exception {
		when(service.begin(any(), any())).thenReturn(Optional.empty());

		boolean proceed = interceptor.preHandle(wrapped(rawRequest(KEY)), new ContentCachingResponseWrapper(new MockHttpServletResponse()),
				handler("create"));

		assertThat(proceed).isTrue();
		verify(service).begin(eq(new IdempotencyKeyRef("", "POST", "/api/v1/orders", KEY)), eq(sha256Hex(BODY)));
	}

	@Test
	void replayStoredResponseAndStopTheHandler() throws Exception {
		IdempotencyRecord stored = IdempotencyRecord.inProgress(new IdempotencyKeyRef("", "POST", "/api/v1/orders", KEY), "h",
				Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-02T10:00:00Z"));
		stored.complete(201, "application/json", "{\"ok\":true}", Instant.parse("2026-12-02T10:00:00Z"));
		when(service.begin(any(), any())).thenReturn(Optional.of(stored));
		MockHttpServletResponse rawResponse = new MockHttpServletResponse();
		ContentCachingResponseWrapper response = new ContentCachingResponseWrapper(rawResponse);

		boolean proceed = interceptor.preHandle(wrapped(rawRequest(KEY)), response, handler("create"));

		assertThat(proceed).isFalse();
		assertThat(rawResponse.getStatus()).isEqualTo(201);
		assertThat(rawResponse.getHeader("Idempotent-Replayed")).isEqualTo("true");
		assertThat(rawResponse.getContentType()).isEqualTo("application/json");
		assertThat(new String(response.getContentAsByteArray(), StandardCharsets.UTF_8)).isEqualTo("{\"ok\":true}");
	}

	@Test
	void scopeTheKeyToTheAuthenticatedUser() throws Exception {
		SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("somchai", null, List.of()));
		when(service.begin(any(), any())).thenReturn(Optional.empty());

		interceptor.preHandle(wrapped(rawRequest(KEY)), new ContentCachingResponseWrapper(new MockHttpServletResponse()), handler("create"));

		verify(service).begin(eq(new IdempotencyKeyRef("somchai", "POST", "/api/v1/orders", KEY)), any());
	}

	@Test
	void useEmptyScopeForAnAnonymousCaller() throws Exception {
		SecurityContextHolder.getContext().setAuthentication(
				new AnonymousAuthenticationToken("key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));
		when(service.begin(any(), any())).thenReturn(Optional.empty());

		interceptor.preHandle(wrapped(rawRequest(KEY)), new ContentCachingResponseWrapper(new MockHttpServletResponse()), handler("create"));

		verify(service).begin(eq(new IdempotencyKeyRef("", "POST", "/api/v1/orders", KEY)), any());
	}

	@Test
	void storeTheResponseAfterASuccessfulHandler() throws Exception {
		when(service.begin(any(), any())).thenReturn(Optional.empty());
		CachedBodyRequest request = wrapped(rawRequest(KEY));
		ContentCachingResponseWrapper response = new ContentCachingResponseWrapper(new MockHttpServletResponse());
		interceptor.preHandle(request, response, handler("create"));
		response.setStatus(201);
		response.setContentType("application/json");
		response.getOutputStream().write("{\"id\":1}".getBytes(StandardCharsets.UTF_8));

		interceptor.afterCompletion(request, response, handler("create"), null);

		verify(service).complete(eq(new IdempotencyKeyRef("", "POST", "/api/v1/orders", KEY)), eq(201), eq("application/json"),
				eq("{\"id\":1}"));
		verify(service, never()).release(any());
	}

	@Test
	void releaseTheKeyAfterAClientError() throws Exception {
		MockHttpServletRequest request = claimedRequest();
		ContentCachingResponseWrapper response = new ContentCachingResponseWrapper(new MockHttpServletResponse());
		response.setStatus(422);

		interceptor.afterCompletion(request, response, handler("create"), null);

		verify(service).release(eq(new IdempotencyKeyRef("", "POST", "/api/v1/orders", KEY)));
		verify(service, never()).complete(any(), anyInt(), any(), any());
	}

	@Test
	void releaseTheKeyWhenTheHandlerThrew() throws Exception {
		MockHttpServletRequest request = claimedRequest();
		ContentCachingResponseWrapper response = new ContentCachingResponseWrapper(new MockHttpServletResponse());

		interceptor.afterCompletion(request, response, handler("create"), new IllegalStateException("boom"));

		verify(service).release(any());
		verify(service, never()).complete(any(), anyInt(), any(), any());
	}

	@Test
	void doNothingAfterCompletionWhenTheKeyWasNeverClaimed() throws Exception {
		interceptor.afterCompletion(rawRequest(KEY), new MockHttpServletResponse(), handler("create"), null);

		verifyNoInteractions(service);
	}

	/**
	 * preHandle stores the claim as a request attribute, so the same MockHttpServletRequest has to be reused for afterCompletion.
	 */
	private MockHttpServletRequest claimedRequest() throws Exception {
		when(service.begin(any(), any())).thenReturn(Optional.empty());
		MockHttpServletRequest request = rawRequest(KEY);
		interceptor.preHandle(new CachedBodyRequest(request, BODY.getBytes(StandardCharsets.UTF_8)),
				new ContentCachingResponseWrapper(new MockHttpServletResponse()), handler("create"));
		return request;
	}
}
