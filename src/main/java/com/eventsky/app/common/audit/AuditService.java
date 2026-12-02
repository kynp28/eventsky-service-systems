package com.eventsky.app.common.audit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Writes one row to audit_logs with plain SQL instead of a JPA entity, because the table uses PostgreSQL enum, jsonb and inet
 * columns and is append-only. The insert joins the caller's transaction, so a change and its audit row commit or roll back together.
 * Pass a DTO, a record or a Map as before and after, not a JPA entity: an entity with lazy or two-way relations cannot be turned into JSON,
 * and the resulting error would roll back the business change.
 */
@Service
public class AuditService {

	static final String INSERT_SQL = """
			INSERT INTO audit_logs (actor_id, action, target_type, target_id, before_data, after_data, ip_address, user_agent)
			VALUES (:actorId, CAST(:action AS audit_action), CAST(:targetType AS audit_target_type), :targetId,
			        CAST(:beforeData AS jsonb), CAST(:afterData AS jsonb), CAST(:ipAddress AS inet), :userAgent)""";

	static final int USER_AGENT_MAX_LENGTH = 300;
	static final String MASK = "***";

	private static final List<String> SENSITIVE_WORD = List.of("password", "token", "secret", "accountnumber");
	private static final Pattern UUID_PATTERN = Pattern.compile("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");

	private final NamedParameterJdbcTemplate jdbcTemplate;
	private final JsonMapper jsonMapper;

	public AuditService(NamedParameterJdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
		this.jdbcTemplate = jdbcTemplate;
		this.jsonMapper = jsonMapper;
	}

	/**
	 * MANDATORY throws when there is no running transaction, which is how a caller that forgot one is caught.
	 * A failed insert is not swallowed: the business change must not commit without its audit row.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(AuditAction action, AuditTargetType targetType, UUID targetId, Object before, Object after) {
		HttpServletRequest request = currentRequest();
		jdbcTemplate.update(INSERT_SQL, new MapSqlParameterSource()
				.addValue("actorId", actorId())
				.addValue("action", action.name())
				.addValue("targetType", targetType.name())
				.addValue("targetId", targetId)
				.addValue("beforeData", toJson(before))
				.addValue("afterData", toJson(after))
				.addValue("ipAddress", request == null ? null : ipAddressOf(request))
				.addValue("userAgent", request == null ? null : userAgentOf(request)));
	}

	private String toJson(Object value) {
		if (value == null) {
			return null;
		}
		return jsonMapper.writeValueAsString(redact(jsonMapper.convertValue(value, Object.class)));
	}

	/**
	 * A snapshot may carry a password hash or a token, and audit rows can never be edited afterwards, so they are masked before writing.
	 * A key is masked when its name contains password, token, secret or accountNumber, ignoring case, underscore and dash, so
	 * passwordHash, password_hash, refresh-token and clientSecret are all caught. This also masks a harmless name such as tokenType.
	 */
	private static Object redact(Object value) {
		if (value instanceof Map<?, ?> map) {
			Map<String, Object> masked = new LinkedHashMap<>();
			map.forEach((key, child) -> {
				String name = String.valueOf(key);
				masked.put(name, isSensitive(name) ? MASK : redact(child));
			});
			return masked;
		}
		if (value instanceof List<?> list) {
			return list.stream().map(AuditService::redact).toList();
		}
		return value;
	}

	private static boolean isSensitive(String key) {
		String normalized = key.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
		return SENSITIVE_WORD.stream().anyMatch(normalized::contains);
	}

	private static UUID actorId() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken) {
			return null;
		}
		return UUID_PATTERN.matcher(authentication.getName()).matches() ? UUID.fromString(authentication.getName()) : null;
	}

	private static HttpServletRequest currentRequest() {
		return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attribute ? attribute.getRequest() : null;
	}

	/**
	 * The address comes from the socket, as in the rate limiter. A link-local IPv6 address carries a zone suffix such as %eth0,
	 * which the inet type rejects, and a rejected insert would roll back the business change, so the suffix is dropped.
	 */
	private static String ipAddressOf(HttpServletRequest request) {
		String address = request.getRemoteAddr();
		int zone = address.indexOf('%');
		return zone >= 0 ? address.substring(0, zone) : address;
	}

	private static String userAgentOf(HttpServletRequest request) {
		String userAgent = request.getHeader("User-Agent");
		return userAgent == null || userAgent.length() <= USER_AGENT_MAX_LENGTH ? userAgent : userAgent.substring(0, USER_AGENT_MAX_LENGTH);
	}
}
