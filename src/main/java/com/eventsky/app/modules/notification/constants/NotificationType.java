package com.eventsky.app.modules.notification.constants;

/**
 * Must match the notification_type enum in the database; EnumSchemaTest fails if the two drift apart.
 */
public enum NotificationType {
	EMAIL_VERIFICATION,
	PASSWORD_RESET,
	ORDER_CONFIRMATION,
	TICKET_ISSUED,
	PAYMENT_FAILED,
	ORDER_EXPIRED,
	EVENT_REMINDER,
	EVENT_CHANGED,
	EVENT_CANCELLED,
	REFUND_UPDATE,
	WAITLIST_OFFER,
	TRANSFER_REQUEST,
	INVITATION,
	SURVEY_REQUEST,
	EVENT_APPROVAL_RESULT,
	PAYOUT_UPDATE,
	ANNOUNCEMENT,
	TEAM_INVITATION
}
