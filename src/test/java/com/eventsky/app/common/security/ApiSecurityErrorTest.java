package com.eventsky.app.common.security;

import com.eventsky.app.common.constants.TraceConstant;
import com.eventsky.app.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.mvc.method.annotation.ExceptionHandlerExceptionResolver;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * The first tests use the real exception resolver with the real GlobalExceptionHandler, so they prove the 401 and 403 body is an ApiResponse.
 */
class ApiSecurityErrorTest {

	private AnnotationConfigApplicationContext context;
	private ApiAuthenticationEntryPoint entryPoint;
	private ApiAccessDeniedHandler accessDeniedHandler;

	@BeforeEach
	void setUp() {
		context = new AnnotationConfigApplicationContext(GlobalExceptionHandler.class);
		ExceptionHandlerExceptionResolver resolver = new ExceptionHandlerExceptionResolver();
		resolver.setApplicationContext(context);
		resolver.setMessageConverters(List.of(new JacksonJsonHttpMessageConverter()));
		resolver.afterPropertiesSet();
		entryPoint = new ApiAuthenticationEntryPoint(resolver);
		accessDeniedHandler = new ApiAccessDeniedHandler(resolver);
	}

	@AfterEach
	void tearDown() {
		MDC.clear();
		context.close();
	}

	@Test
	void answer401AsAnApiResponseWithABearerChallenge() throws Exception {
		MDC.put(TraceConstant.MDC_KEY, "trace-401");
		MockHttpServletResponse response = new MockHttpServletResponse();

		entryPoint.commence(new MockHttpServletRequest("GET", "/api/v1/orders"), response, new BadCredentialsException("bad"));

		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
		assertThat(response.getContentType()).startsWith("application/json");
		assertThat(response.getContentAsString()).contains("\"success\":false", "\"code\":\"UNAUTHORIZED\"");
		assertThat(response.getContentAsString()).doesNotContain("traceId");
	}

	@Test
	void answer403AsAnApiResponse() throws Exception {
		MDC.put(TraceConstant.MDC_KEY, "trace-403");
		MockHttpServletResponse response = new MockHttpServletResponse();

		accessDeniedHandler.handle(new MockHttpServletRequest("DELETE", "/api/v1/events/1"), response, new AccessDeniedException("no"));

		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentType()).startsWith("application/json");
		assertThat(response.getContentAsString()).contains("\"success\":false", "\"code\":\"FORBIDDEN\"");
		assertThat(response.getContentAsString()).doesNotContain("traceId");
	}

	@Test
	void notExposeTheExceptionMessageToTheClient() throws Exception {
		MockHttpServletResponse unauthorized = new MockHttpServletResponse();
		MockHttpServletResponse forbidden = new MockHttpServletResponse();

		entryPoint.commence(new MockHttpServletRequest(), unauthorized, new BadCredentialsException("secret-detail-401"));
		accessDeniedHandler.handle(new MockHttpServletRequest(), forbidden, new AccessDeniedException("secret-detail-403"));

		assertThat(unauthorized.getContentAsString()).doesNotContain("secret-detail-401");
		assertThat(forbidden.getContentAsString()).doesNotContain("secret-detail-403");
	}

	@Test
	void fallBackToSendErrorWhenTheResolverCannotRenderTheError() throws Exception {
		HandlerExceptionResolver cannotRender = mock(HandlerExceptionResolver.class);
		MockHttpServletResponse unauthorized = new MockHttpServletResponse();
		MockHttpServletResponse forbidden = new MockHttpServletResponse();

		new ApiAuthenticationEntryPoint(cannotRender).commence(new MockHttpServletRequest(), unauthorized, new BadCredentialsException("bad"));
		new ApiAccessDeniedHandler(cannotRender).handle(new MockHttpServletRequest(), forbidden, new AccessDeniedException("no"));

		assertThat(unauthorized.getStatus()).isEqualTo(401);
		assertThat(unauthorized.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
		assertThat(forbidden.getStatus()).isEqualTo(403);
	}
}
