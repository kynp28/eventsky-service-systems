package com.eventsky.app.common.constants;

public final class ErrorCodeConstant {

	public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
	public static final String IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY = "IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY";
	public static final String IDEMPOTENCY_KEY_IN_PROGRESS = "IDEMPOTENCY_KEY_IN_PROGRESS";
	public static final String RATE_LIMITED = "RATE_LIMITED";

	private ErrorCodeConstant() {
	}
}
