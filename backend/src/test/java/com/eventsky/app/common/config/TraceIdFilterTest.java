package com.eventsky.app.common.config;

import com.eventsky.app.common.constants.TraceConstant;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TraceIdFilterTest {

	private final TraceIdFilter filter = new TraceIdFilter();

	@Test
	void generateUuidWhenHeaderMissing() throws Exception {
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicReference<String> traceIdInChain = new AtomicReference<>();

		filter.doFilter(new MockHttpServletRequest(), response, (req, res) -> traceIdInChain.set(MDC.get(TraceConstant.MDC_KEY)));

		String header = response.getHeader(TraceConstant.HEADER);
		assertThat(UUID.fromString(header)).isNotNull();
		assertThat(traceIdInChain.get()).isEqualTo(header);
	}

	@Test
	void reuseValidHeaderFromClient() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.addHeader(TraceConstant.HEADER, "client-trace-123");
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicReference<String> traceIdInChain = new AtomicReference<>();

		filter.doFilter(request, response, (req, res) -> traceIdInChain.set(MDC.get(TraceConstant.MDC_KEY)));

		assertThat(response.getHeader(TraceConstant.HEADER)).isEqualTo("client-trace-123");
		assertThat(traceIdInChain.get()).isEqualTo("client-trace-123");
	}

	@Test
	void replaceHeaderWithIllegalCharacterOrTooLongValue() throws Exception {
		for (String illegal : new String[] {"bad value\nforged", "x".repeat(65), " "}) {
			MockHttpServletRequest request = new MockHttpServletRequest();
			request.addHeader(TraceConstant.HEADER, illegal);
			MockHttpServletResponse response = new MockHttpServletResponse();

			filter.doFilter(request, response, (req, res) -> {
			});

			assertThat(response.getHeader(TraceConstant.HEADER)).isNotEqualTo(illegal);
			assertThat(UUID.fromString(response.getHeader(TraceConstant.HEADER))).isNotNull();
		}
	}

	@Test
	void clearMdcAfterChainEvenWhenChainThrow() {
		MockHttpServletResponse response = new MockHttpServletResponse();

		assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest(), response, (req, res) -> {
			throw new IllegalStateException("boom");
		})).isInstanceOf(IllegalStateException.class).hasMessage("boom");

		assertThat(MDC.get(TraceConstant.MDC_KEY)).isNull();
	}
}
