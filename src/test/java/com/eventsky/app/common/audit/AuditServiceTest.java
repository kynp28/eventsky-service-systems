package com.eventsky.app.common.audit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditServiceTest {

	private static final UUID ACTOR = UUID.fromString("11111111-2222-4333-8444-555555555555");
	private static final UUID TARGET = UUID.fromString("aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee");

	public record EventSnapshot(String title, int capacity) {
	}

	private final NamedParameterJdbcTemplate jdbcTemplate = mock(NamedParameterJdbcTemplate.class);
	private final AuditService service = new AuditService(jdbcTemplate, JsonMapper.builder().build());

	@AfterEach
	void clearContext() {
		SecurityContextHolder.clearContext();
		RequestContextHolder.resetRequestAttributes();
	}

	private SqlParameterSource record(AuditAction action, AuditTargetType targetType, UUID targetId, Object before, Object after) {
		service.record(action, targetType, targetId, before, after);
		ArgumentCaptor<SqlParameterSource> captor = ArgumentCaptor.forClass(SqlParameterSource.class);
		verify(jdbcTemplate).update(eq(AuditService.INSERT_SQL), captor.capture());
		return captor.getValue();
	}

	private static void login(String name) {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(name, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
	}

	private static void requestFrom(String remoteAddr, String userAgent) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr(remoteAddr);
		if (userAgent != null) {
			request.addHeader("User-Agent", userAgent);
		}
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
	}

	@Test
	void writeEveryColumnFromTheActionTheActorAndTheRequest() {
		login(ACTOR.toString());
		requestFrom("203.0.113.9", "Mozilla/5.0");

		SqlParameterSource parameter = record(AuditAction.UPDATE, AuditTargetType.EVENT, TARGET,
				Map.of("status", "DRAFT"), Map.of("status", "PUBLISHED"));

		assertThat(parameter.getValue("actorId")).isEqualTo(ACTOR);
		assertThat(parameter.getValue("action")).isEqualTo("UPDATE");
		assertThat(parameter.getValue("targetType")).isEqualTo("EVENT");
		assertThat(parameter.getValue("targetId")).isEqualTo(TARGET);
		assertThat(parameter.getValue("beforeData")).isEqualTo("{\"status\":\"DRAFT\"}");
		assertThat(parameter.getValue("afterData")).isEqualTo("{\"status\":\"PUBLISHED\"}");
		assertThat(parameter.getValue("ipAddress")).isEqualTo("203.0.113.9");
		assertThat(parameter.getValue("userAgent")).isEqualTo("Mozilla/5.0");
	}

	@Test
	void storeSqlNullWhenThereIsNoBeforeOrAfterSnapshot() {
		SqlParameterSource parameter = record(AuditAction.CREATE, AuditTargetType.EVENT, TARGET, null, Map.of("title", "Summit"));

		assertThat(parameter.getValue("beforeData")).isNull();
		assertThat(parameter.getValue("afterData")).isEqualTo("{\"title\":\"Summit\"}");
	}

	@Test
	void acceptATargetlessEntryForActionsThatHaveNoSingleTarget() {
		SqlParameterSource parameter = record(AuditAction.EXPORT, AuditTargetType.EVENT, null, null, null);

		assertThat(parameter.getValue("targetId")).isNull();
		assertThat(parameter.getValue("afterData")).isNull();
	}

	@Test
	void serializeAnObjectSnapshotToJson() {
		SqlParameterSource parameter = record(AuditAction.DELETE, AuditTargetType.EVENT, TARGET, new EventSnapshot("Summit", 800), null);

		assertThat((String) parameter.getValue("beforeData")).contains("\"title\":\"Summit\"", "\"capacity\":800");
	}

	@Test
	void maskSensitiveKeysAtAnyDepthAndInsideListsWhateverTheCase() {
		Map<String, Object> nested = new LinkedHashMap<>();
		nested.put("Token", "token-value");
		nested.put("ok", 1);
		Map<String, Object> snapshot = new LinkedHashMap<>();
		snapshot.put("name", "somchai");
		snapshot.put("password", "password-value");
		snapshot.put("passwordHash", "hash-value");
		snapshot.put("password_hash", "snake-hash-value");
		snapshot.put("refresh-token", "dash-token-value");
		snapshot.put("clientSecret", "client-secret-value");
		snapshot.put("account_number", "987-654");
		snapshot.put("nested", nested);
		snapshot.put("list", List.of(Map.of("secret", "secret-value"), Map.of("accountNumber", "123-456")));

		String json = (String) record(AuditAction.UPDATE, AuditTargetType.USER, TARGET, null, snapshot).getValue("afterData");

		assertThat(json).contains("\"name\":\"somchai\"", "\"password\":\"***\"", "\"passwordHash\":\"***\"", "\"Token\":\"***\"",
				"\"ok\":1", "\"secret\":\"***\"", "\"accountNumber\":\"***\"", "\"password_hash\":\"***\"", "\"refresh-token\":\"***\"",
				"\"clientSecret\":\"***\"", "\"account_number\":\"***\"");
		assertThat(json).doesNotContain("password-value", "hash-value", "token-value", "secret-value", "123-456", "snake-hash-value",
				"dash-token-value", "client-secret-value", "987-654");
	}

	@Test
	void leaveIpAndUserAgentEmptyOutsideARequest() {
		SqlParameterSource parameter = record(AuditAction.PAYOUT, AuditTargetType.PAYOUT, TARGET, null, null);

		assertThat(parameter.getValue("ipAddress")).isNull();
		assertThat(parameter.getValue("userAgent")).isNull();
	}

	@Test
	void dropTheZoneSuffixOfALinkLocalIpv6AddressBecauseInetRejectsIt() {
		requestFrom("fe80::1%eth0", null);

		SqlParameterSource parameter = record(AuditAction.LOGIN, AuditTargetType.USER, TARGET, null, null);

		assertThat(parameter.getValue("ipAddress")).isEqualTo("fe80::1");
		assertThat(parameter.getValue("userAgent")).isNull();
	}

	@Test
	void cutTheUserAgentToTheColumnLength() {
		requestFrom("203.0.113.9", "a".repeat(400));

		SqlParameterSource parameter = record(AuditAction.LOGIN, AuditTargetType.USER, TARGET, null, null);

		assertThat((String) parameter.getValue("userAgent")).hasSize(300);
	}

	@Test
	void leaveTheActorEmptyWhenNobodyIsLoggedIn() {
		assertThat(record(AuditAction.CREATE, AuditTargetType.EVENT, TARGET, null, null).getValue("actorId")).isNull();
	}

	@Test
	void leaveTheActorEmptyForAnAnonymousCallerAndForANonUuidName() {
		SecurityContextHolder.getContext().setAuthentication(
				new AnonymousAuthenticationToken("key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));
		service.record(AuditAction.CREATE, AuditTargetType.EVENT, TARGET, null, null);
		login("somchai");
		service.record(AuditAction.CREATE, AuditTargetType.EVENT, TARGET, null, null);
		login("1-1-1-1-1");
		service.record(AuditAction.CREATE, AuditTargetType.EVENT, TARGET, null, null);

		ArgumentCaptor<SqlParameterSource> captor = ArgumentCaptor.forClass(SqlParameterSource.class);
		verify(jdbcTemplate, times(3)).update(eq(AuditService.INSERT_SQL), captor.capture());
		assertThat(captor.getAllValues()).extracting(parameter -> parameter.getValue("actorId")).containsOnlyNulls();
	}

	@Test
	void letADatabaseErrorPropagateSoTheBusinessChangeRollsBack() {
		when(jdbcTemplate.update(anyString(), any(SqlParameterSource.class))).thenThrow(new DataIntegrityViolationException("fk"));

		assertThatThrownBy(() -> service.record(AuditAction.CREATE, AuditTargetType.EVENT, TARGET, null, null))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void requireARunningTransaction() throws NoSuchMethodException {
		Transactional transactional = AuditService.class.getMethod("record", AuditAction.class, AuditTargetType.class, UUID.class,
				Object.class, Object.class).getAnnotation(Transactional.class);

		assertThat(transactional.propagation()).isEqualTo(Propagation.MANDATORY);
	}
}
