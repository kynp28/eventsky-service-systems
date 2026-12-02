package com.eventsky.app.common.idempotency;

import com.eventsky.app.common.exception.BaseException;
import com.eventsky.app.common.exception.GlobalExceptionHandler;
import com.eventsky.app.common.response.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Filter, interceptor, service and exception handler wired together over an in-memory repository.
 */
class IdempotencyEndpointTest {

	private static final String KEY = "6b1f2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d";
	private static final String OTHER_KEY = "0f9e8d7c-6b5a-4e3d-9d8c-7b6a5f4e3d2c";

	private final InMemoryIdempotencyRecordRepository store = new InMemoryIdempotencyRecordRepository();
	private final ProbeController controller = new ProbeController();
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		IdempotencyInterceptor interceptor = new IdempotencyInterceptor(new IdempotencyService(store.repository()));
		mockMvc = MockMvcBuilders.standaloneSetup(controller)
				.addFilters(new IdempotencyFilter())
				.addInterceptors(interceptor)
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
	}

	private static MockHttpServletRequestBuilder order(String path, String key, String body) {
		MockHttpServletRequestBuilder request = post(path).contentType(MediaType.APPLICATION_JSON).content(body);
		return key == null ? request : request.header("Idempotency-Key", key);
	}

	@Test
	void retryWithTheSameKeyAndBodyReplaysTheFirstResponseWithoutRunningTheHandlerAgain() throws Exception {
		mockMvc.perform(order("/probe/order", KEY, "{\"mode\":\"ok\"}"))
				.andExpect(status().isCreated())
				.andExpect(header().doesNotExist("Idempotent-Replayed"))
				.andExpect(jsonPath("$.data.execution").value(1));

		mockMvc.perform(order("/probe/order", KEY, "{\"mode\":\"ok\"}"))
				.andExpect(status().isCreated())
				.andExpect(header().string("Idempotent-Replayed", "true"))
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.execution").value(1));

		assertThat(controller.executionCount.get()).isEqualTo(1);
	}

	@Test
	void sameKeyWithADifferentBodyIsRejectedWith422AndTheHandlerDoesNotRun() throws Exception {
		mockMvc.perform(order("/probe/order", KEY, "{\"mode\":\"ok\"}")).andExpect(status().isCreated());

		mockMvc.perform(order("/probe/order", KEY, "{\"mode\":\"other\"}"))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.error.code").value("IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY"));

		assertThat(controller.executionCount.get()).isEqualTo(1);
	}

	@Test
	void aDifferentKeyRunsTheHandlerAgain() throws Exception {
		mockMvc.perform(order("/probe/order", KEY, "{\"mode\":\"ok\"}")).andExpect(status().isCreated());

		mockMvc.perform(order("/probe/order", OTHER_KEY, "{\"mode\":\"ok\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data.execution").value(2));
	}

	@Test
	void missingHeaderIsRejectedWith400AndTheHandlerDoesNotRun() throws Exception {
		mockMvc.perform(order("/probe/order", null, "{\"mode\":\"ok\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.error.detail[0].field").value("Idempotency-Key"));

		assertThat(controller.executionCount.get()).isZero();
	}

	@Test
	void aFailedRequestIsNotStoredSoTheSameKeyCanBeRetried() throws Exception {
		mockMvc.perform(order("/probe/order", KEY, "{\"mode\":\"fail\"}"))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));
		assertThat(store.recordList()).isEmpty();

		mockMvc.perform(order("/probe/order", KEY, "{\"mode\":\"ok\"}"))
				.andExpect(status().isCreated())
				.andExpect(header().doesNotExist("Idempotent-Replayed"))
				.andExpect(jsonPath("$.data.execution").value(1));
	}

	@Test
	void anIdempotentEndpointThatTakesNoBodyStillReplays() throws Exception {
		mockMvc.perform(post("/probe/empty").header("Idempotency-Key", KEY))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data").value(1));

		mockMvc.perform(post("/probe/empty").header("Idempotency-Key", KEY))
				.andExpect(status().isCreated())
				.andExpect(header().string("Idempotent-Replayed", "true"))
				.andExpect(jsonPath("$.data").value(1));

		assertThat(controller.executionCount.get()).isEqualTo(1);
	}

	@Test
	void theSameUuidInUpperCaseReplaysTheFirstResponse() throws Exception {
		mockMvc.perform(order("/probe/order", KEY, "{\"mode\":\"ok\"}")).andExpect(status().isCreated());

		mockMvc.perform(order("/probe/order", KEY.toUpperCase(), "{\"mode\":\"ok\"}"))
				.andExpect(header().string("Idempotent-Replayed", "true"))
				.andExpect(jsonPath("$.data.execution").value(1));

		assertThat(controller.executionCount.get()).isEqualTo(1);
	}

	@Test
	void aNonJsonBodyOnAnIdempotentEndpointIsRejectedWith415() throws Exception {
		mockMvc.perform(post("/probe/order").header("Idempotency-Key", KEY).contentType(MediaType.TEXT_PLAIN).content("x"))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.error.code").value("UNSUPPORTED_MEDIA_TYPE"));

		assertThat(controller.executionCount.get()).isZero();
	}

	@Test
	void anEndpointWithoutTheAnnotationIgnoresTheHeader() throws Exception {
		mockMvc.perform(order("/probe/plain", KEY, "{}")).andExpect(status().isOk());
		mockMvc.perform(order("/probe/plain", KEY, "{}")).andExpect(status().isOk());

		assertThat(controller.executionCount.get()).isEqualTo(2);
		assertThat(store.recordList()).isEmpty();
	}

	@RestController
	static class ProbeController {

		final AtomicInteger executionCount = new AtomicInteger();

		@Idempotent
		@PostMapping("/probe/order")
		ResponseEntity<ApiResponse<Map<String, Integer>>> create(@RequestBody Map<String, String> body) {
			if ("fail".equals(body.get("mode"))) {
				throw new BaseException(HttpStatus.UNPROCESSABLE_ENTITY, "BUSINESS_RULE", "rejected");
			}
			return ResponseEntity.status(HttpStatus.CREATED)
					.body(ApiResponse.ok(Map.of("execution", executionCount.incrementAndGet())));
		}

		@Idempotent
		@PostMapping("/probe/empty")
		ResponseEntity<ApiResponse<Integer>> empty() {
			return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(executionCount.incrementAndGet()));
		}

		@PostMapping("/probe/plain")
		ApiResponse<Integer> plain() {
			return ApiResponse.ok(executionCount.incrementAndGet());
		}
	}
}
