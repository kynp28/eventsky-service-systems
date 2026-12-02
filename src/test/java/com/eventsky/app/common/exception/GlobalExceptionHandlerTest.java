package com.eventsky.app.common.exception;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.eventsky.app.common.constants.TraceConstant;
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
		assertThat(((ApiResponse<?>) response.getBody()).code()).isEqualTo("INTERNAL_SERVER_ERROR");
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
				.andExpect(jsonPath("$.code").value("EVENT_INVALID_STATE"))
				.andExpect(jsonPath("$.message").value("event is not editable"))
				.andExpect(jsonPath("$.data").doesNotExist());
	}

	@Test
	void businessExceptionWithoutCodeUseTheStatusNameAsCode() throws Exception {
		mockMvc.perform(get("/probe/no-code"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"))
				.andExpect(jsonPath("$.message").value("event not found"));
	}

	@Test
	void invalidBodyReturnFieldAndIssueInTheMessage() throws Exception {
		mockMvc.perform(post("/probe/body").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.message").value("name: name required"));
	}

	@Test
	void malformedJsonReturnBadRequestWithoutParserInternal() throws Exception {
		mockMvc.perform(post("/probe/body").contentType(MediaType.APPLICATION_JSON).content("{not json"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(content().string(not(containsString("JsonParseException"))));
	}

	@Test
	void parameterTypeMismatchReturnBadRequest() throws Exception {
		mockMvc.perform(get("/probe/number").param("id", "abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
	}

	@Test
	void unsupportedMethodReturnMethodNotAllowed() throws Exception {
		mockMvc.perform(post("/probe/base"))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
	}

	@Test
	void constraintViolationReturnFieldAndIssueInTheMessage() throws Exception {
		mockMvc.perform(get("/probe/violation"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.message").value(containsString("name")));
	}

	@Test
	void authenticationExceptionReturnUnauthorized() throws Exception {
		mockMvc.perform(get("/probe/unauthenticated"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	void accessDeniedReturnForbidden() throws Exception {
		mockMvc.perform(get("/probe/denied"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	void unexpectedExceptionHideInternalMessageAndStackTrace() throws Exception {
		mockMvc.perform(get("/probe/boom"))
				.andExpect(status().is(HttpStatus.INTERNAL_SERVER_ERROR.value()))
				.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
				.andExpect(jsonPath("$.message").value("Internal server error"))
				.andExpect(content().string(not(containsString("db password"))))
				.andExpect(content().string(not(containsString("stackTrace"))));
	}

	public record ProbeBody(@NotBlank(message = "name required") String name) {
	}

	@RestController
	static class ProbeController {

		@GetMapping("/probe/base")
		String base() {
			throw new BusinessException(HttpStatus.CONFLICT, "event is not editable", "EVENT_INVALID_STATE");
		}

		@GetMapping("/probe/no-code")
		String noCode() {
			throw new BusinessException(HttpStatus.NOT_FOUND, "event not found");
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
