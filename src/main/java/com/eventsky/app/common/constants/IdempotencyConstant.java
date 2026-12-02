package com.eventsky.app.common.constants;

import java.time.Duration;

public final class IdempotencyConstant {

	public static final String HEADER = "Idempotency-Key";
	public static final String REPLAY_HEADER = "Idempotent-Replayed";

	public static final Duration RECORD_TTL = Duration.ofHours(24);
	public static final Duration IN_PROGRESS_TTL = Duration.ofMinutes(5);

	private IdempotencyConstant() {
	}
}
