package com.eventsky.app.common.constant;

public final class ErrorCodeConstant {

	public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
	public static final String IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY = "IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY";
	public static final String IDEMPOTENCY_KEY_IN_PROGRESS = "IDEMPOTENCY_KEY_IN_PROGRESS";
	public static final String RATE_LIMITED = "RATE_LIMITED";
	public static final String EMAIL_ALREADY_EXISTS = "EMAIL_ALREADY_EXISTS";
	public static final String TOKEN_INVALID_OR_EXPIRED = "TOKEN_INVALID_OR_EXPIRED";
	public static final String INVALID_CREDENTIALS = "INVALID_CREDENTIALS";
	public static final String EMAIL_NOT_VERIFIED = "EMAIL_NOT_VERIFIED";
	public static final String ACCOUNT_LOCKED = "ACCOUNT_LOCKED";
	public static final String ACCOUNT_SUSPENDED = "ACCOUNT_SUSPENDED";
	public static final String REFRESH_TOKEN_REUSED = "REFRESH_TOKEN_REUSED";

	private ErrorCodeConstant() {
	}
}
