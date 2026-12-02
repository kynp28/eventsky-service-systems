package com.eventsky.app.modules.user.constants;

/**
 * Must match the system_role enum in the database; EnumSchemaTest fails if the two drift apart.
 */
public enum SystemRole {
	ADMIN,
	USER
}
