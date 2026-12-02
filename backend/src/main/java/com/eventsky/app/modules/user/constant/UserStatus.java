package com.eventsky.app.modules.user.constant;

/**
 * Must match the user_status enum in the database; EnumSchemaTest fails if the two drift apart.
 */
public enum UserStatus {
	PENDING_VERIFICATION,
	ACTIVE,
	SUSPENDED,
	DEACTIVATED
}
