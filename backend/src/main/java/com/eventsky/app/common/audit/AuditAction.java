package com.eventsky.app.common.audit;

/**
 * Must match the audit_action enum in the database; AuditSchemaTest fails if the two drift apart.
 */
public enum AuditAction {
	CREATE,
	UPDATE,
	DELETE,
	APPROVE,
	REJECT,
	SUSPEND,
	RESTORE,
	LOGIN,
	LOGOUT,
	REFUND,
	PAYOUT,
	EXPORT,
	PERMISSION_CHANGE
}
