package com.eventsky.app.common.audit;

/**
 * Must match the audit_target_type enum in the database; AuditSchemaTest fails if the two drift apart.
 */
public enum AuditTargetType {
	USER,
	ORGANIZATION,
	EVENT,
	TICKET_TYPE,
	ORDER,
	PAYMENT,
	REFUND,
	PAYOUT,
	PROMO_CODE,
	SETTING
}
