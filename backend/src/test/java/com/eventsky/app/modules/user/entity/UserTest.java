package com.eventsky.app.modules.user.entity;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class UserTest {

	private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
	private static final Duration LOCK = Duration.ofMinutes(15);

	private static User user() {
		return User.register("somchai@example.com", "{bcrypt}hash", "Somchai", null, false, NOW);
	}

	@Test
	void aNewUserIsNotLocked() {
		assertThat(user().isLocked(NOW)).isFalse();
		assertThat(user().getFailedLoginCount()).isZero();
	}

	@Test
	void fourWrongPasswordsDoNotLock() {
		User user = user();

		for (int i = 0; i < 4; i++) {
			user.recordFailedLogin(NOW, 5, LOCK);
		}

		assertThat(user.getFailedLoginCount()).isEqualTo((short) 4);
		assertThat(user.isLocked(NOW)).isFalse();
	}

	@Test
	void theFifthWrongPasswordLocksFor15MinutesAndStartsTheCountAgain() {
		User user = user();

		for (int i = 0; i < 5; i++) {
			user.recordFailedLogin(NOW, 5, LOCK);
		}

		assertThat(user.getLockedUntil()).isEqualTo(NOW.plus(LOCK));
		assertThat(user.isLocked(NOW.plusSeconds(899))).isTrue();
		assertThat(user.isLocked(NOW.plus(LOCK))).isFalse();
		assertThat(user.getFailedLoginCount()).isZero();
	}

	@Test
	void aSuccessfulLoginClearsTheCountAndTheLockAndRemembersTheTime() {
		User user = user();
		for (int i = 0; i < 3; i++) {
			user.recordFailedLogin(NOW, 5, LOCK);
		}

		user.recordSuccessfulLogin(NOW.plusSeconds(60));

		assertThat(user.getFailedLoginCount()).isZero();
		assertThat(user.getLockedUntil()).isNull();
		assertThat(user.getLastLoginAt()).isEqualTo(NOW.plusSeconds(60));
	}
}
