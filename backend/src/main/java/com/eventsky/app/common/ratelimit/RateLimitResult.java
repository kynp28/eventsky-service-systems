package com.eventsky.app.common.ratelimit;

/**
 * firstRejection is true only for the first rejection after an allowed request, so the caller can log a streak once.
 */
public record RateLimitResult(boolean allowed, int limit, int remaining, long retryAfterSecond, boolean firstRejection) {
}
