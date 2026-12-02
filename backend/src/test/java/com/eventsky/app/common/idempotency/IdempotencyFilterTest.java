package com.eventsky.app.common.idempotency;

import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.util.ContentCachingResponseWrapper;
import org.springframework.web.util.WebUtils;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyFilterTest {

	private final IdempotencyFilter filter = new IdempotencyFilter();

	@Test
	void requestWithoutHeaderPassesUntouched() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/orders");
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicReference<ServletRequest> seenRequest = new AtomicReference<>();
		AtomicReference<ServletResponse> seenResponse = new AtomicReference<>();

		filter.doFilter(request, response, (req, res) -> {
			seenRequest.set(req);
			seenResponse.set(res);
		});

		assertThat(seenRequest.get()).isSameAs(request);
		assertThat(seenResponse.get()).isSameAs(response);
	}

	@Test
	void cacheBodyForTheHandlerAndCopyTheBufferedResponseBack() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/orders");
		request.addHeader("Idempotency-Key", "6b1f2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");
		request.setContent("{\"a\":1}".getBytes(StandardCharsets.UTF_8));
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicReference<String> bodyReadByHandler = new AtomicReference<>();
		AtomicReference<byte[]> bodyCached = new AtomicReference<>();
		AtomicReference<Boolean> responseIsBuffered = new AtomicReference<>();

		filter.doFilter(request, response, (req, res) -> {
			bodyReadByHandler.set(new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
			bodyCached.set(WebUtils.getNativeRequest(req, CachedBodyRequest.class).getBody());
			responseIsBuffered.set(WebUtils.getNativeResponse(res, ContentCachingResponseWrapper.class) != null);
			res.getOutputStream().write("hello".getBytes(StandardCharsets.UTF_8));
		});

		assertThat(bodyReadByHandler.get()).isEqualTo("{\"a\":1}");
		assertThat(new String(bodyCached.get(), StandardCharsets.UTF_8)).isEqualTo("{\"a\":1}");
		assertThat(responseIsBuffered.get()).isTrue();
		assertThat(response.getContentAsString()).isEqualTo("hello");
	}

	@Test
	void rejectBodyOverTheLimitWith413WithoutCallingTheChain() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/orders");
		request.addHeader("Idempotency-Key", "6b1f2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");
		request.setContent(new byte[IdempotencyFilter.MAX_BODY_BYTE + 1]);
		MockHttpServletResponse response = new MockHttpServletResponse();
		MockFilterChain chain = new MockFilterChain();

		filter.doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(413);
		assertThat(chain.getRequest()).isNull();
	}

	@Test
	void acceptBodyExactlyAtTheLimit() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/orders");
		request.addHeader("Idempotency-Key", "6b1f2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");
		request.setContent(new byte[IdempotencyFilter.MAX_BODY_BYTE]);
		MockHttpServletResponse response = new MockHttpServletResponse();
		MockFilterChain chain = new MockFilterChain();

		filter.doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(chain.getRequest()).isNotNull();
	}

	@Test
	void skipReadRequestEvenWithTheHeader() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/exports/orders");
		request.addHeader("Idempotency-Key", "6b1f2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");
		MockHttpServletResponse response = new MockHttpServletResponse();
		MockFilterChain chain = new MockFilterChain();

		filter.doFilter(request, response, chain);

		assertThat(chain.getRequest()).isSameAs(request);
		assertThat(chain.getResponse()).isSameAs(response);
	}

	@Test
	void skipFileUploadAndFormBodyWithoutBufferingOrCappingThem() throws Exception {
		for (String contentType : new String[] {"multipart/form-data; boundary=x", "application/x-www-form-urlencoded",
				"application/octet-stream", "not a media type"}) {
			MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/events/1/cover");
			request.addHeader("Idempotency-Key", "6b1f2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");
			request.setContentType(contentType);
			request.setContent(new byte[IdempotencyFilter.MAX_BODY_BYTE + 1]);
			MockHttpServletResponse response = new MockHttpServletResponse();
			MockFilterChain chain = new MockFilterChain();

			filter.doFilter(request, response, chain);

			assertThat(chain.getRequest()).as(contentType).isSameAs(request);
			assertThat(response.getStatus()).as(contentType).isEqualTo(200);
		}
	}

	@Test
	void bufferJsonBodyWithCharsetStructuredSuffixOrNoContentType() throws Exception {
		for (String contentType : new String[] {"application/json", "application/json;charset=UTF-8", "application/problem+json", null}) {
			MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/orders");
			request.addHeader("Idempotency-Key", "6b1f2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");
			if (contentType != null) {
				request.setContentType(contentType);
			}
			MockHttpServletResponse response = new MockHttpServletResponse();
			MockFilterChain chain = new MockFilterChain();

			filter.doFilter(request, response, chain);

			assertThat(chain.getRequest()).as(String.valueOf(contentType)).isInstanceOf(CachedBodyRequest.class);
		}
	}
}
