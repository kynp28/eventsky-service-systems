package com.eventsky.app.modules.auth.service;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.common.security.Sha256;
import com.eventsky.app.modules.auth.config.AuthProperty;
import com.eventsky.app.modules.auth.constants.AuthTokenType;
import com.eventsky.app.modules.auth.entity.AuthTokenEntity;
import com.eventsky.app.modules.auth.repository.AuthTokenRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VerificationTokenServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

	private final AuthTokenRepository repository = mock(AuthTokenRepository.class);
	private final VerificationTokenService service = new VerificationTokenService(repository,
			new AuthProperty("https://app.example.com/verify-email?token=", Duration.ofHours(24)));
	private final UUID userId = UUID.randomUUID();

	private AuthTokenEntity token(String raw, Instant createdAt, Instant expiresAt, Instant usedAt) {
		AuthTokenEntity token = AuthTokenEntity.issue(userId, AuthTokenType.EMAIL_VERIFICATION, Sha256.hex(raw), expiresAt);
		ReflectionTestUtils.setField(token, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(token, "createdAt", createdAt);
		ReflectionTestUtils.setField(token, "usedAt", usedAt);
		return token;
	}

	private void givenStored(AuthTokenEntity token, String raw) {
		when(repository.findByTokenHashAndType(Sha256.hex(raw), AuthTokenType.EMAIL_VERIFICATION)).thenReturn(Optional.of(token));
	}

	private void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, ex -> {
			assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
			assertThat(ex.getCode()).isEqualTo("TOKEN_INVALID_OR_EXPIRED");
		});
	}

	// issue

	@Test
	void issueStoresOnlyTheHashAndReturnsTheRawToken() {
		String raw = service.issue(userId, NOW);

		ArgumentCaptor<AuthTokenEntity> saved = ArgumentCaptor.forClass(AuthTokenEntity.class);
		verify(repository).save(saved.capture());
		assertThat(raw).hasSize(43);
		assertThat(saved.getValue().getTokenHash()).isEqualTo(Sha256.hex(raw)).isNotEqualTo(raw);
		assertThat(saved.getValue().getUserId()).isEqualTo(userId);
		assertThat(saved.getValue().getType()).isEqualTo(AuthTokenType.EMAIL_VERIFICATION);
		assertThat(saved.getValue().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
	}

	@Test
	void issueReturnsADifferentTokenEachTime() {
		assertThat(service.issue(userId, NOW)).isNotEqualTo(service.issue(userId, NOW));
	}

	// consume

	@Test
	void consumeSpendsTheTokenAndReturnsItsUser() {
		AuthTokenEntity token = token("raw", NOW.minusSeconds(60), NOW.plusSeconds(3600), null);
		givenStored(token, "raw");
		when(repository.markUsed(token.getId(), NOW)).thenReturn(1);

		assertThat(service.consume(" raw ", NOW)).isEqualTo(userId);
	}

	@Test
	void consumeRejectsAnUnknownToken() {
		when(repository.findByTokenHashAndType(anyString(), eq(AuthTokenType.EMAIL_VERIFICATION))).thenReturn(Optional.empty());

		assertInvalid(() -> service.consume("nope", NOW));
	}

	@Test
	void consumeRejectsAnExpiredToken() {
		givenStored(token("raw", NOW.minusSeconds(7200), NOW.minusSeconds(1), null), "raw");

		assertInvalid(() -> service.consume("raw", NOW));
	}

	@Test
	void consumeRejectsATokenThatWasAlreadyUsed() {
		givenStored(token("raw", NOW.minusSeconds(60), NOW.plusSeconds(3600), NOW.minusSeconds(30)), "raw");

		assertInvalid(() -> service.consume("raw", NOW));
	}

	@Test
	void consumeLosesTheRaceWhenAnotherRequestSpentTheTokenFirst() {
		AuthTokenEntity token = token("raw", NOW.minusSeconds(60), NOW.plusSeconds(3600), null);
		givenStored(token, "raw");
		when(repository.markUsed(token.getId(), NOW)).thenReturn(0);

		assertInvalid(() -> service.consume("raw", NOW));
	}

	// resend limit

	private void givenRecentTokens(int count) {
		List<AuthTokenEntity> recent = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			recent.add(token("t" + i, NOW.minus(Duration.ofMinutes(50 - i * 10L)), NOW.plusSeconds(3600), null));
		}
		when(repository.findByUserIdAndTypeAndCreatedAtAfterOrderByCreatedAtAsc(userId, AuthTokenType.EMAIL_VERIFICATION,
				NOW.minus(Duration.ofHours(1)))).thenReturn(recent);
	}

	@Test
	void allowAnotherEmailWhileThereAreAtMostThreeInTheLastHour() {
		for (int count = 0; count <= 3; count++) {
			givenRecentTokens(count);

			service.ensureResendAllowed(userId, NOW);
		}
	}

	@Test
	void allowThreeResendsAfterTheSignUpEmailAndRejectTheFourth() {
		givenRecentTokens(4);

		assertThatThrownBy(() -> service.ensureResendAllowed(userId, NOW)).isInstanceOfSatisfying(BusinessException.class, ex -> {
			assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
			assertThat(ex.getCode()).isEqualTo("RATE_LIMITED");
			// the oldest token was created 50 minutes ago, so it leaves the one-hour window in 10 minutes
			assertThat(ex.getRetryAfterSecond()).isEqualTo(600L);
		});
	}

	@Test
	void waitUntilEnoughOldTokensLeaveTheWindowWhenThereAreMoreThanFour() {
		givenRecentTokens(5);

		assertThatThrownBy(() -> service.ensureResendAllowed(userId, NOW))
				.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getRetryAfterSecond()).isEqualTo(1200L));
	}
}
