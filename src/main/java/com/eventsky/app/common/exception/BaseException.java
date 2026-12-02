package com.eventsky.app.common.exception;

import com.eventsky.app.common.response.ApiErrorDetail;
import org.springframework.http.HttpStatus;

import java.util.List;

public class BaseException extends RuntimeException {

	private final HttpStatus status;
	private final String code;
	private final List<ApiErrorDetail> detail;

	public BaseException(HttpStatus status, String code, String message) {
		this(status, code, message, List.of());
	}

	public BaseException(HttpStatus status, String code, String message, List<ApiErrorDetail> detail) {
		super(message);
		this.status = status;
		this.code = code;
		this.detail = detail;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getCode() {
		return code;
	}

	public List<ApiErrorDetail> getDetail() {
		return detail;
	}
}
