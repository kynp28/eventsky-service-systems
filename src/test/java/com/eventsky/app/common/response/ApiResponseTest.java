package com.eventsky.app.common.response;

import com.eventsky.app.common.constants.TraceConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ApiResponseTest {

	@AfterEach
	void clearMdc() {
		MDC.clear();
	}

	@Test
	void okCarryDataWithoutMetaAndError() {
		ApiResponse<String> response = ApiResponse.ok("payload");

		assertThat(response.success()).isTrue();
		assertThat(response.data()).isEqualTo("payload");
		assertThat(response.meta()).isNull();
		assertThat(response.error()).isNull();
	}

	@Test
	void okWithMetaCarryPagingValue() {
		ApiResponse<String> response = ApiResponse.ok("payload", new ApiMeta(2, 20, 134, 7));

		assertThat(response.meta()).isEqualTo(new ApiMeta(2, 20, 134, 7));
	}

	@Test
	void errorCarryCodeMessageDetailAndTraceIdFromMdc() {
		MDC.put(TraceConstant.MDC_KEY, "trace-1");
		List<ApiErrorDetail> detail = List.of(new ApiErrorDetail("name", "must not be blank"));

		ApiResponse<Void> response = ApiResponse.error("VALIDATION_ERROR", "Validation failed", detail);

		assertThat(response.success()).isFalse();
		assertThat(response.data()).isNull();
		assertThat(response.error()).isEqualTo(new ApiError("VALIDATION_ERROR", "Validation failed", detail, "trace-1"));
	}

	@Test
	void errorWithoutMdcHaveNullTraceIdAndEmptyDetail() {
		ApiResponse<Void> response = ApiResponse.error("NOT_FOUND", "missing");

		assertThat(response.error().traceId()).isNull();
		assertThat(response.error().detail()).isEmpty();
	}
}
