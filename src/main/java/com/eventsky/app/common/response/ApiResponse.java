package com.eventsky.app.common.response;

import com.eventsky.app.common.constants.TraceConstant;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.slf4j.MDC;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(boolean success, T data, ApiMeta meta, ApiError error) {

	public static <T> ApiResponse<T> ok(T data) {
		return new ApiResponse<>(true, data, null, null);
	}

	public static <T> ApiResponse<T> ok(T data, ApiMeta meta) {
		return new ApiResponse<>(true, data, meta, null);
	}

	public static <T> ApiResponse<T> error(String code, String message) {
		return error(code, message, List.of());
	}

	public static <T> ApiResponse<T> error(String code, String message, List<ApiErrorDetail> detail) {
		return new ApiResponse<>(false, null, null, new ApiError(code, message, detail, MDC.get(TraceConstant.MDC_KEY)));
	}
}
