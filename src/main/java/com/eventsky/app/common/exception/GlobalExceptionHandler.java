package com.eventsky.app.common.exception;

import com.eventsky.app.common.constants.TraceConstant;
import com.eventsky.app.common.response.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.ArrayList;
import java.util.List;

import static com.eventsky.app.common.constants.ErrorCodeConstant.VALIDATION_ERROR;

/**
 * Extends ResponseEntityExceptionHandler so Spring MVC's own exceptions (404, 405, 415, malformed JSON,
 * type mismatch) are rendered as ApiResponse instead of falling into the catch-all 500.
 * The trace id is not in the body; it is the X-Trace-Id response header and the traceId in the logs.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException ex) {
		ResponseEntity.BodyBuilder builder = ResponseEntity.status(ex.getStatus());
		if (ex.getRetryAfterSecond() != null) {
			builder.header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSecond()));
		}
		return builder.body(ApiResponse.error(ex.getMessage(), ex.getCode()));
	}

	@ExceptionHandler(ConstraintViolationException.class)
	public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex) {
		List<String> issueList = new ArrayList<>();
		ex.getConstraintViolations().forEach(violation ->
				issueList.add(violation.getPropertyPath() + ": " + violation.getMessage()));
		return ResponseEntity.badRequest().body(ApiResponse.error(String.join("; ", issueList), VALIDATION_ERROR));
	}

	@ExceptionHandler(AuthenticationException.class)
	public ResponseEntity<ApiResponse<Void>> handleAuthentication() {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("Authentication required", "UNAUTHORIZED"));
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ApiResponse<Void>> handleAccessDenied() {
		return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponse.error("Access denied", "FORBIDDEN"));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex) {
		log.error("Unhandled exception traceId={}", MDC.get(TraceConstant.MDC_KEY), ex);
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
				.body(ApiResponse.error("Internal server error", "INTERNAL_ERROR"));
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		List<String> issueList = new ArrayList<>();
		for (ObjectError error : ex.getBindingResult().getAllErrors()) {
			String field = error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName();
			issueList.add(field + ": " + error.getDefaultMessage());
		}
		return ResponseEntity.status(status).body(ApiResponse.error(String.join("; ", issueList), VALIDATION_ERROR));
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		if (statusCode.is5xxServerError()) {
			log.error("Server error status={} traceId={}", statusCode.value(), MDC.get(TraceConstant.MDC_KEY), ex);
		}
		HttpStatus status = HttpStatus.resolve(statusCode.value());
		String code = statusCode.value() == HttpStatus.BAD_REQUEST.value() ? VALIDATION_ERROR
				: status != null ? status.name() : "ERROR";
		String message = body instanceof ProblemDetail problem && problem.getDetail() != null ? problem.getDetail()
				: status != null ? status.getReasonPhrase() : "Error";
		return ResponseEntity.status(statusCode).headers(headers).body(ApiResponse.error(message, code));
	}
}
