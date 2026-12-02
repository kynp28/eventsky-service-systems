package com.eventsky.app.common.response;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApiResponseTest {

	@Test
	void okCarryDataWithOkMessageAndNoCode() {
		ApiResponse<String> response = ApiResponse.ok("data");

		assertThat(response.success()).isTrue();
		assertThat(response.message()).isEqualTo("OK");
		assertThat(response.data()).isEqualTo("data");
		assertThat(response.code()).isNull();
	}

	@Test
	void errorCarryMessageAndCodeWithoutData() {
		ApiResponse<Void> response = ApiResponse.error("Validation failed", "VALIDATION_ERROR");

		assertThat(response.success()).isFalse();
		assertThat(response.message()).isEqualTo("Validation failed");
		assertThat(response.code()).isEqualTo("VALIDATION_ERROR");
		assertThat(response.data()).isNull();
	}
}
