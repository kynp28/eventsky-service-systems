package com.eventsky.app.modules.auth.service;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.common.security.Sha256;
import com.eventsky.app.modules.auth.config.JwtProperty;
import com.eventsky.app.modules.auth.entity.RefreshToken;
import com.eventsky.app.modules.auth.repository.RefreshTokenRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RefreshTokenServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

	private final RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
	private final RefreshTokenService service = new RefreshTokenService(repository,
			new JwtProperty("0123456789abcdef0123456789abcdef", Duration.ofMinutes(15), Duration.ofDays(7)));
	private final UUID userId = UUID.randomUUID();
	private final UUID familyId = UUID.randomUUID();

	private RefreshToken stored(String raw, Instant expiresAt, Instant revokedAt) {
		RefreshToken token = RefreshToken.issue(userId, familyId, Sha256.hex(raw), expiresAt);
		ReflectionTestUtils.setField(token, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(token, "revokedAt", revokedAt);
		when(repository.findByTokenHash(Sha256.hex(raw))).thenReturn(Optional.of(token));
		return token;
	}

	private void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String code) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, ex -> {
			assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
			assertThat(ex.getCode()).isEqualTo(code);
		});
	}

	// start

	@Test
	void startSessionStoresOnlyTheHashInANewFamilyThatLasts7Days() {
		String raw = service.startSession(userId, NOW);

		ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
		verify(repository).save(saved.capture());
		assertThat(raw).hasSize(43);
		assertThat(saved.getValue().getTokenHash()).isEqualTo(Sha256.hex(raw)).isNotEqualTo(raw);
		assertThat(saved.getValue().getUserId()).isEqualTo(userId);
		assertThat(saved.getValue().getFamilyId()).isNotNull();
		assertThat(saved.getValue().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
	}

	@Test
	void eachSessionGetsItsOwnFamilyAndTokens() {
		ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);

		String first = service.startSession(userId, NOW);
		String second = service.startSession(userId, NOW);

		verify(repository, org.mockito.Mockito.times(2)).save(saved.capture());
		assertThat(first).isNotEqualTo(second);
		assertThat(saved.getAllValues().get(0).getFamilyId()).isNotEqualTo(saved.getAllValues().get(1).getFamilyId());
	}

	// rotate

	@Test
	void rotateSpendsTheTokenAndIssuesANewOneInTheSameFamily() {
		RefreshToken old = stored("old", NOW.plusSeconds(3600), null);
		when(repository.revoke(old.getId(), NOW)).thenReturn(1);

		RefreshTokenService.Issued issued = service.rotate(" old ", NOW);

		ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
		verify(repository).save(saved.capture());
		assertThat(issued.userId()).isEqualTo(userId);
		assertThat(issued.familyId()).isEqualTo(familyId);
		assertThat(issued.rawToken()).isNotEqualTo("old");
		assertThat(saved.getValue().getFamilyId()).isEqualTo(familyId);
		assertThat(saved.getValue().getTokenHash()).isEqualTo(Sha256.hex(issued.rawToken()));
		assertThat(saved.getValue().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
		verify(repository, never()).revokeFamily(any(), any());
	}

	@Test
	void rotateRejectsAnUnknownToken() {
		when(repository.findByTokenHash(any())).thenReturn(Optional.empty());

		assertRejected(() -> service.rotate("nope", NOW), "TOKEN_INVALID_OR_EXPIRED");
		verify(repository, never()).save(any());
	}

	@Test
	void rotateRejectsAnExpiredTokenWithoutEndingTheSession() {
		stored("old", NOW.minusSeconds(1), null);

		assertRejected(() -> service.rotate("old", NOW), "TOKEN_INVALID_OR_EXPIRED");
		verify(repository, never()).revokeFamily(any(), any());
	}

	@Test
	void rotateTreatsAnAlreadyUsedTokenAsTheftAndEndsTheWholeSession() {
		stored("old", NOW.plusSeconds(3600), NOW.minusSeconds(60));

		assertRejected(() -> service.rotate("old", NOW), "REFRESH_TOKEN_REUSED");

		verify(repository).revokeFamily(familyId, NOW);
		verify(repository, never()).save(any());
	}

	@Test
	void rotateEndsTheSessionWhenAnotherRequestSpentTheTokenAMomentAgo() {
		RefreshToken old = stored("old", NOW.plusSeconds(3600), null);
		when(repository.revoke(old.getId(), NOW)).thenReturn(0);

		assertRejected(() -> service.rotate("old", NOW), "REFRESH_TOKEN_REUSED");

		verify(repository).revokeFamily(familyId, NOW);
		verify(repository, never()).save(any());
	}

	// end

	@Test
	void endSessionRevokesTheFamilyOfAnOwnToken() {
		stored("mine", NOW.plusSeconds(3600), null);

		service.endSession("mine", userId, NOW);

		verify(repository).revokeFamily(familyId, NOW);
	}

	@Test
	void endSessionIgnoresAnotherUsersTokenAndAnUnknownToken() {
		stored("theirs", NOW.plusSeconds(3600), null);
		when(repository.findByTokenHash(Sha256.hex("unknown"))).thenReturn(Optional.empty());

		service.endSession("theirs", UUID.randomUUID(), NOW);
		service.endSession("unknown", userId, NOW);

		verify(repository, never()).revokeFamily(any(), any());
	}

	@Test
	void endFamilyRevokesEveryActiveTokenOfTheFamily() {
		service.endFamily(familyId, NOW);

		verify(repository).revokeFamily(familyId, NOW);
	}
}
