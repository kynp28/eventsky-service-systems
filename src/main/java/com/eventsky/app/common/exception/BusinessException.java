package com.eventsky.app.common.exception;

import org.springframework.http.HttpStatus;

/** A rule or input problem that the caller can fix, carried to the client with its HTTP status and error code. */
public class BusinessException extends RuntimeException {

	private final HttpStatus status;
	private final String code;

	public BusinessException(HttpStatus status, String message) {
		this(status, message, status.name());
	}

	public BusinessException(HttpStatus status, String message, String code) {
		super(message);
		this.status = status;
		this.code = code;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getCode() {
		return code;
	}
}
