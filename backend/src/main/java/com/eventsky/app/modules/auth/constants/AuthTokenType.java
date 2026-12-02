package com.eventsky.app.modules.auth.constants;

/**
 * Must match the auth_token_type enum in the database; EnumSchemaTest fails if the two drift apart.
 */
public enum AuthTokenType {
	EMAIL_VERIFICATION,
	PASSWORD_RESET,
	EMAIL_CHANGE
}
