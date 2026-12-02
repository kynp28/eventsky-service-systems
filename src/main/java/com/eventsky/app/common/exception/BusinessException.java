package com.eventsky.app.common.exception;

import org.springframework.http.HttpStatus;

import static com.eventsky.app.common.constants.ErrorCodeConstant.RATE_LIMITED;

/** A rule or input problem that the caller can fix, carried to the client with its HTTP status and error code. */
public class BusinessException extends RuntimeException {

	private final HttpStatus status;
	private final String code;
	private final Long retryAfterSecond;

	public BusinessException(HttpStatus status, String message) {
		this(status, message, status.name());
	}

	public BusinessException(HttpStatus status, String message, String code) {
		this(status, message, code, null);
	}

	private BusinessException(HttpStatus status, String message, String code, Long retryAfterSecond) {
		super(message);
		this.status = status;
		this.code = code;
		this.retryAfterSecond = retryAfterSecond;
	}

	/** 429 with the number of seconds the client should wait, sent as the Retry-After header. */
	public static BusinessException tooManyRequests(String message, long retryAfterSecond) {
		return new BusinessException(HttpStatus.TOO_MANY_REQUESTS, message, RATE_LIMITED, retryAfterSecond);
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getCode() {
		return code;
	}

	public Long getRetryAfterSecond() {
		return retryAfterSecond;
	}
}
