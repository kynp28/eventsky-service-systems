package com.eventsky.app.modules.notification.service;

import com.eventsky.app.modules.notification.constants.NotificationType;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Puts an email in the notifications queue with status QUEUED. A separate job sends it, so a slow mail provider never delays or fails
 * the request. It uses plain SQL because the table has PostgreSQL enum and jsonb columns, and it joins the caller's transaction, so the
 * email is queued only if the business change commits.
 */
@Service
public class NotificationService {

	public static final String INSERT_SQL = """
			INSERT INTO notifications (user_id, type, channel, to_address, subject, body)
			VALUES (:userId, CAST(:type AS notification_type), CAST(:channel AS notification_channel), :toAddress, :subject, :body)""";

	private static final String EMAIL_CHANNEL = "EMAIL";

	private final NamedParameterJdbcTemplate jdbcTemplate;

	public NotificationService(NamedParameterJdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void queueEmail(UUID userId, NotificationType type, String toAddress, String subject, String body) {
		jdbcTemplate.update(INSERT_SQL, new MapSqlParameterSource()
				.addValue("userId", userId)
				.addValue("type", type.name())
				.addValue("channel", EMAIL_CHANNEL)
				.addValue("toAddress", toAddress)
				.addValue("subject", subject)
				.addValue("body", body));
	}
}
