package com.eventsky.app.common.exception;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.eventsky.app.common.constants.TraceConstant;
import com.eventsky.app.common.response.ApiErrorDetail;
import com.eventsky.app.common.response.ApiResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;

class GlobalExceptionHandlerTest {

	private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
	private final ListAppender<ILoggingEvent> logAppender = new ListAppender<>();
	private final Logger handlerLogger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		MDC.put(TraceConstant.MDC_KEY, "trace-test");
		logAppender.start();
		handlerLogger.addAppender(logAppender);
		mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController())
				.setControllerAdvice(handler)
				.build();
	}

	@AfterEach
	void tearDown() {
		MDC.clear();
		handlerLogger.detachAppender(logAppender);
		logAppender.stop();
	}

	@Test
	void springServerErrorIsLoggedWithTraceIdAndStillReturnApiResponse() {
		ResponseEntity<Object> response = handler.handleExceptionInternal(new HttpMessageNotWritableException("cannot write"),
				null, new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, null);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
		assertThat(((ApiResponse<?>) response.getBody()).error().code()).isEqualTo("INTERNAL_SERVER_ERROR");
		assertThat(logAppender.list).hasSize(1);
		ILoggingEvent event = logAppender.list.get(0);
		assertThat(event.getLevel()).isEqualTo(Level.ERROR);
		assertThat(event.getFormattedMessage()).contains("status=500").contains("traceId=trace-test");
		assertThat(event.getThrowableProxy().getMessage()).isEqualTo("cannot write");
	}

	@Test
	void springClientErrorIsNotLogged() {
		ResponseEntity<Object> response = handler.handleExceptionInternal(new HttpMessageNotWritableException("x"),
				null, new HttpHeaders(), HttpStatus.NOT_FOUND, null);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(logAppender.list).isEmpty();
	}

	@Test
	void baseExceptionKeepStatusAndCode() throws Exception {
		mockMvc.perform(get("/probe/base"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error.code").value("EVENT_INVALID_STATE"))
				.andExpect(jsonPath("$.error.message").value("event is not editable"))
				.andExpect(jsonPath("$.error.traceId").value("trace-test"))
				.andExpect(jsonPath("$.data").doesNotExist())
				.andExpect(jsonPath("$.error.detail").doesNotExist());
	}

	@Test
	void baseExceptionWithDetailReturnDetailList() throws Exception {
		mockMvc.perform(get("/probe/base-detail"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.error.detail[0].field").value("size"))
				.andExpect(jsonPath("$.error.detail[0].issue").value("too big"));
	}

	@Test
	void invalidBodyReturnFieldDetail() throws Exception {
		mockMvc.perform(post("/probe/body").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.error.detail[0].field").value("name"))
				.andExpect(jsonPath("$.error.detail[0].issue").value("name required"));
	}

	@Test
	void malformedJsonReturnBadRequestWithoutParserInternal() throws Exception {
		mockMvc.perform(post("/probe/body").contentType(MediaType.APPLICATION_JSON).content("{not json"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
				.andExpect(content().string(not(containsString("JsonParseException"))));
	}

	@Test
	void parameterTypeMismatchReturnBadRequest() throws Exception {
		mockMvc.perform(get("/probe/number").param("id", "abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
	}

	@Test
	void unsupportedMethodReturnMethodNotAllowed() throws Exception {
		mockMvc.perform(post("/probe/base"))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"))
				.andExpect(jsonPath("$.error.traceId").value("trace-test"));
	}

	@Test
	void constraintViolationReturnFieldDetail() throws Exception {
		mockMvc.perform(get("/probe/violation"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.error.detail[0].field").value("name"));
	}

	@Test
	void authenticationExceptionReturnUnauthorized() throws Exception {
		mockMvc.perform(get("/probe/unauthenticated"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
	}

	@Test
	void accessDeniedReturnForbidden() throws Exception {
		mockMvc.perform(get("/probe/denied"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
	}

	@Test
	void unexpectedExceptionHideInternalMessageAndStackTrace() throws Exception {
		mockMvc.perform(get("/probe/boom"))
				.andExpect(status().is(HttpStatus.INTERNAL_SERVER_ERROR.value()))
				.andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
				.andExpect(jsonPath("$.error.message").value("Internal server error"))
				.andExpect(jsonPath("$.error.traceId").value("trace-test"))
				.andExpect(content().string(not(containsString("db password"))))
				.andExpect(content().string(not(containsString("stackTrace"))));
	}

	public record ProbeBody(@NotBlank(message = "name required") String name) {
	}

	@RestController
	static class ProbeController {

		@GetMapping("/probe/base")
		String base() {
			throw new BaseException(HttpStatus.CONFLICT, "EVENT_INVALID_STATE", "event is not editable");
		}

		@GetMapping("/probe/base-detail")
		String baseDetail() {
			throw new BaseException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed",
					List.of(new ApiErrorDetail("size", "too big")));
		}

		@PostMapping("/probe/body")
		String body(@Valid @RequestBody ProbeBody body) {
			return body.name();
		}

		@GetMapping("/probe/number")
		String number(@RequestParam int id) {
			return String.valueOf(id);
		}

		@GetMapping("/probe/violation")
		String violation() {
			Set<ConstraintViolation<ProbeBody>> violationSet = Validation.buildDefaultValidatorFactory().getValidator()
					.validate(new ProbeBody(""));
			throw new ConstraintViolationException(violationSet);
		}

		@GetMapping("/probe/unauthenticated")
		String unauthenticated() {
			throw new BadCredentialsException("bad");
		}

		@GetMapping("/probe/denied")
		String denied() {
			throw new AccessDeniedException("no");
		}

		@GetMapping("/probe/boom")
		String boom() {
			throw new IllegalStateException("db password is hunter2");
		}
	}
}
