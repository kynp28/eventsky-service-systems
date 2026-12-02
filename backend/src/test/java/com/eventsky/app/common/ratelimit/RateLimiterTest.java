package com.eventsky.app.common.ratelimit;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {

	static final class MutableClock extends Clock {

		private Instant now;

		MutableClock(Instant now) {
			this.now = now;
		}

		void advance(Duration duration) {
			now = now.plus(duration);
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}

	private final MutableClock clock = new MutableClock(Instant.parse("2026-12-02T10:00:00Z"));
	private final RateLimiter limiter = new RateLimiter(clock);

	@Test
	void allowUpToTheLimitThenRejectWithTheWaitUntilTheNextToken() {
		assertThat(limiter.tryAcquire("k", 3)).isEqualTo(new RateLimitResult(true, 3, 2, 0, false));
		assertThat(limiter.tryAcquire("k", 3)).isEqualTo(new RateLimitResult(true, 3, 1, 0, false));
		assertThat(limiter.tryAcquire("k", 3)).isEqualTo(new RateLimitResult(true, 3, 0, 0, false));

		assertThat(limiter.tryAcquire("k", 3)).isEqualTo(new RateLimitResult(false, 3, 0, 20, true));
	}

	@Test
	void flagOnlyTheFirstRejectionOfAStreakAndFlagAgainAfterAnAllowedRequest() {
		assertThat(limiter.tryAcquire("k", 1).allowed()).isTrue();

		assertThat(limiter.tryAcquire("k", 1).firstRejection()).isTrue();
		assertThat(limiter.tryAcquire("k", 1).firstRejection()).isFalse();
		assertThat(limiter.tryAcquire("k", 1).firstRejection()).isFalse();

		clock.advance(Duration.ofMinutes(1));
		assertThat(limiter.tryAcquire("k", 1).allowed()).isTrue();
		assertThat(limiter.tryAcquire("k", 1).firstRejection()).isTrue();
	}

	@Test
	void refillOneTokenEveryWindowDividedByLimit() {
		for (int i = 0; i < 10; i++) {
			limiter.tryAcquire("k", 10);
		}

		clock.advance(Duration.ofSeconds(5));
		assertThat(limiter.tryAcquire("k", 10).allowed()).isFalse();

		clock.advance(Duration.ofSeconds(2));
		assertThat(limiter.tryAcquire("k", 10).allowed()).isTrue();
	}

	@Test
	void neverRefillAboveTheLimitAfterALongIdle() {
		limiter.tryAcquire("k", 5);
		clock.advance(Duration.ofMinutes(10));

		int allowed = 0;
		for (int i = 0; i < 10; i++) {
			if (limiter.tryAcquire("k", 5).allowed()) {
				allowed++;
			}
		}

		assertThat(allowed).isEqualTo(5);
	}

	@Test
	void keepEachKeyIndependent() {
		limiter.tryAcquire("a", 1);

		assertThat(limiter.tryAcquire("a", 1).allowed()).isFalse();
		assertThat(limiter.tryAcquire("b", 1).allowed()).isTrue();
	}

	@Test
	void askToWaitAtLeastOneSecondEvenWhenTheNextTokenIsSooner() {
		for (int i = 0; i < 600; i++) {
			limiter.tryAcquire("k", 600);
		}

		assertThat(limiter.tryAcquire("k", 600)).isEqualTo(new RateLimitResult(false, 600, 0, 1, true));
	}

	@Test
	void dropBucketsIdleForMoreThanTwoMinutesAndKeepActiveOnes() {
		limiter.tryAcquire("idle", 5);
		limiter.tryAcquire("active", 5);
		clock.advance(Duration.ofSeconds(90));
		limiter.tryAcquire("active", 5);
		assertThat(limiter.size()).isEqualTo(2);

		clock.advance(Duration.ofSeconds(60));
		limiter.tryAcquire("new", 5);

		assertThat(limiter.size()).isEqualTo(2);
	}
}
