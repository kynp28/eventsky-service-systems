package com.eventsky.app.modules.user.constants;

/**
 * Must match the user_status enum in the database; EnumSchemaTest fails if the two drift apart.
 */
public enum UserStatus {
	PENDING_VERIFICATION,
	ACTIVE,
	SUSPENDED,
	DEACTIVATED
}
