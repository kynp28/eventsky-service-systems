package com.eventsky.app.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Standard response body; code (when present) is a machine-readable reason such as RATE_LIMITED. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(boolean success, String message, T data, String code) {

	public static <T> ApiResponse<T> ok(T data) {
		return new ApiResponse<>(true, "OK", data, null);
	}

	public static <T> ApiResponse<T> error(String message, String code) {
		return new ApiResponse<>(false, message, null, code);
	}
}
