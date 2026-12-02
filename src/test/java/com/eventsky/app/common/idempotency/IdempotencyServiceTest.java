package com.eventsky.app.common.idempotency;

import com.eventsky.app.common.exception.BusinessException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IdempotencyServiceTest {

	private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");
	private static final IdempotencyKeyRef REF = new IdempotencyKeyRef("somchai", "POST", "/api/v1/orders",
			"6b1f2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");

	private final InMemoryIdempotencyRecordRepository store = new InMemoryIdempotencyRecordRepository();

	private IdempotencyService serviceAt(Instant now) {
		return new IdempotencyService(store.repository(), Clock.fixed(now, ZoneOffset.UTC));
	}

	private static void assertRejected(ThrowingCallable call, HttpStatus status, String code) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, ex -> {
			assertThat(ex.getStatus()).isEqualTo(status);
			assertThat(ex.getCode()).isEqualTo(code);
		});
	}

	@Test
	void newKeyCreateInProgressRecordAndLetCallerRun() {
		Optional<IdempotencyRecord> replay = serviceAt(T0).begin(REF, "hash-1");

		assertThat(replay).isEmpty();
		assertThat(store.recordList()).singleElement().satisfies(record -> {
			assertThat(record.getStatus()).isEqualTo(IdempotencyStatus.IN_PROGRESS);
			assertThat(record.getRequestHash()).isEqualTo("hash-1");
			assertThat(record.getExpiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(5)));
		});
	}

	@Test
	void sameKeyAndBodyAfterCompletionReplayStoredResponse() {
		IdempotencyService service = serviceAt(T0);
		service.begin(REF, "hash-1");
		service.complete(REF, 201, "application/json", "{\"ok\":true}");

		IdempotencyRecord replay = service.begin(REF, "hash-1").orElseThrow();

		assertThat(replay.getResponseStatus()).isEqualTo(201);
		assertThat(replay.getResponseContentType()).isEqualTo("application/json");
		assertThat(replay.getResponseBody()).isEqualTo("{\"ok\":true}");
	}

	@Test
	void completeKeepResponseFor24Hours() {
		IdempotencyService service = serviceAt(T0);
		service.begin(REF, "hash-1");

		service.complete(REF, 201, "application/json", "{}");

		assertThat(store.recordList().get(0).getExpiresAt()).isEqualTo(T0.plus(Duration.ofHours(24)));
	}

	@Test
	void differentBodyAfterCompletionIsRejectedWith422() {
		IdempotencyService service = serviceAt(T0);
		service.begin(REF, "hash-1");
		service.complete(REF, 201, "application/json", "{}");

		assertRejected(() -> service.begin(REF, "hash-2"), HttpStatus.UNPROCESSABLE_ENTITY,
				"IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY");
	}

	@Test
	void differentBodyWhileInProgressIsRejectedWith422BeforeTheInProgressCheck() {
		IdempotencyService service = serviceAt(T0);
		service.begin(REF, "hash-1");

		assertRejected(() -> service.begin(REF, "hash-2"), HttpStatus.UNPROCESSABLE_ENTITY,
				"IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY");
	}

	@Test
	void sameBodyWhileInProgressIsRejectedWith409() {
		IdempotencyService service = serviceAt(T0);
		service.begin(REF, "hash-1");

		assertRejected(() -> service.begin(REF, "hash-1"), HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_IN_PROGRESS");
	}

	@Test
	void keyOfAnotherUserOrPathIsIndependent() {
		IdempotencyService service = serviceAt(T0);
		service.begin(REF, "hash-1");

		Optional<IdempotencyRecord> otherUser = service.begin(
				new IdempotencyKeyRef("somying", REF.httpMethod(), REF.requestPath(), REF.key()), "hash-1");
		Optional<IdempotencyRecord> otherPath = service.begin(
				new IdempotencyKeyRef(REF.scopeUser(), REF.httpMethod(), "/api/v1/orders/1/payments", REF.key()), "hash-1");

		assertThat(otherUser).isEmpty();
		assertThat(otherPath).isEmpty();
		assertThat(store.recordList()).hasSize(3);
	}

	@Test
	void completedRecordExpiredAfter24HoursStartsFresh() {
		IdempotencyService service = serviceAt(T0);
		service.begin(REF, "hash-1");
		service.complete(REF, 201, "application/json", "{}");

		Optional<IdempotencyRecord> replay = serviceAt(T0.plus(Duration.ofHours(25))).begin(REF, "hash-2");

		assertThat(replay).isEmpty();
		assertThat(store.recordList()).singleElement().satisfies(record -> {
			assertThat(record.getStatus()).isEqualTo(IdempotencyStatus.IN_PROGRESS);
			assertThat(record.getRequestHash()).isEqualTo("hash-2");
		});
	}

	@Test
	void inProgressRecordBlocksFor5MinutesThenFreeTheKeyAfterACrash() {
		serviceAt(T0).begin(REF, "hash-1");

		assertRejected(() -> serviceAt(T0.plus(Duration.ofMinutes(4))).begin(REF, "hash-1"), HttpStatus.CONFLICT,
				"IDEMPOTENCY_KEY_IN_PROGRESS");
		assertThat(serviceAt(T0.plus(Duration.ofMinutes(6))).begin(REF, "hash-1")).isEmpty();
	}

	@Test
	void concurrentInsertOfTheSameKeyIsRejectedWith409() {
		IdempotencyRecordRepository repository = mock(IdempotencyRecordRepository.class);
		when(repository.findByScopeUserAndHttpMethodAndRequestPathAndIdempotencyKey(any(), any(), any(), any()))
				.thenReturn(Optional.empty());
		when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate key"));
		IdempotencyService service = new IdempotencyService(repository, Clock.fixed(T0, ZoneOffset.UTC));

		assertRejected(() -> service.begin(REF, "hash-1"), HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_IN_PROGRESS");
	}

	@Test
	void releaseRemoveTheRecordSoTheKeyCanBeRetried() {
		IdempotencyService service = serviceAt(T0);
		service.begin(REF, "hash-1");

		service.release(REF);

		assertThat(store.recordList()).isEmpty();
		assertThat(service.begin(REF, "hash-1")).isEmpty();
	}

	@Test
	void completeAndReleaseDoNothingWhenTheRecordIsGone() {
		IdempotencyService service = serviceAt(T0);

		service.complete(REF, 201, "application/json", "{}");
		service.release(REF);

		assertThat(store.recordList()).isEmpty();
	}
}
