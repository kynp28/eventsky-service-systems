package com.eventsky.app.common.ratelimit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory token bucket per key. Each instance of the app counts on its own, so with several instances the real
 * limit is the configured limit times the number of instances.
 */
@Component
public class RateLimiter {

	private static final double MILLI_PER_MINUTE = 60_000.0;
	private static final long SWEEP_INTERVAL_MILLI = Duration.ofMinutes(1).toMillis();
	private static final long IDLE_MILLI = Duration.ofMinutes(2).toMillis();

	private final Map<String, Bucket> bucketMap = new ConcurrentHashMap<>();
	private final Clock clock;
	private final AtomicLong lastSweepMilli;

	@Autowired
	public RateLimiter() {
		this(Clock.systemUTC());
	}

	RateLimiter(Clock clock) {
		this.clock = clock;
		this.lastSweepMilli = new AtomicLong(clock.millis());
	}

	public RateLimitResult tryAcquire(String key, int limitPerMinute) {
		long now = clock.millis();
		sweepIfDue(now);
		return bucketMap.computeIfAbsent(key, ignored -> new Bucket(limitPerMinute, now)).acquire(limitPerMinute, now);
	}

	int size() {
		return bucketMap.size();
	}

	/**
	 * A bucket idle for 2 minutes has refilled completely (a full refill takes 1 minute), so dropping it loses no state.
	 */
	private void sweepIfDue(long now) {
		long last = lastSweepMilli.get();
		if (now - last >= SWEEP_INTERVAL_MILLI && lastSweepMilli.compareAndSet(last, now)) {
			bucketMap.values().removeIf(bucket -> bucket.isIdle(now));
		}
	}

	private static final class Bucket {

		private double token;
		private long lastRefillMilli;
		private boolean rejecting;

		Bucket(int limitPerMinute, long now) {
			this.token = limitPerMinute;
			this.lastRefillMilli = now;
		}

		synchronized RateLimitResult acquire(int limitPerMinute, long now) {
			token = Math.min(limitPerMinute, token + (now - lastRefillMilli) * limitPerMinute / MILLI_PER_MINUTE);
			lastRefillMilli = now;
			if (token >= 1) {
				token -= 1;
				rejecting = false;
				return new RateLimitResult(true, limitPerMinute, (int) Math.floor(token), 0, false);
			}
			long retryAfterSecond = Math.max(1, (long) Math.ceil((1 - token) * 60.0 / limitPerMinute));
			boolean firstRejection = !rejecting;
			rejecting = true;
			return new RateLimitResult(false, limitPerMinute, 0, retryAfterSecond, firstRejection);
		}

		synchronized boolean isIdle(long now) {
			return now - lastRefillMilli > IDLE_MILLI;
		}
	}
}
