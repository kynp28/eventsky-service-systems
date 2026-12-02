package com.eventsky.app.modules.auth.service;

import com.eventsky.app.config.JwtConfig;
import com.eventsky.app.modules.auth.config.JwtProperty;
import com.eventsky.app.modules.user.constant.SystemRole;
import com.eventsky.app.modules.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Uses the real encoder and decoder from JwtConfig, so a token that this service signs is exactly what the API accepts. */
class JwtServiceTest {

	private static final String SECRET = "0123456789abcdef0123456789abcdef";

	private final JwtProperty property = new JwtProperty(SECRET, Duration.ofMinutes(15), Duration.ofDays(7));
	private final JwtConfig config = new JwtConfig();
	private final JwtService service = new JwtService(config.jwtEncoder(property), property);
	private final JwtDecoder decoder = config.jwtDecoder(property);

	private static User user(SystemRole role) {
		User user = User.register("somchai@example.com", "{bcrypt}hash", "Somchai", null, false, Instant.now());
		ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(user, "systemRole", role);
		return user;
	}

	@Test
	void signAnAccessTokenWithTheUserIdTheRoleAndA15MinuteLife() {
		User user = user(SystemRole.ADMIN);
		Instant now = Instant.now();

		Jwt jwt = decoder.decode(service.createAccessToken(user, now));

		assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
		assertThat(jwt.getClaimAsString("role")).isEqualTo("ADMIN");
		assertThat(jwt.getClaimAsString("iss")).isEqualTo("eventsky");
		assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
		assertThat(service.accessTokenTtlSecond()).isEqualTo(900L);
	}

	@Test
	void rejectAnExpiredToken() {
		String token = service.createAccessToken(user(SystemRole.USER), Instant.now().minus(Duration.ofHours(1)));

		assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
	}

	@Test
	void rejectATokenSignedWithAnotherSecret() {
		JwtProperty other = new JwtProperty("ffffffffffffffffffffffffffffffff", Duration.ofMinutes(15), Duration.ofDays(7));
		String token = new JwtService(config.jwtEncoder(other), other).createAccessToken(user(SystemRole.USER), Instant.now());

		assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
	}

	@Test
	void rejectATokenWhoseBodyWasChanged() {
		String[] part = service.createAccessToken(user(SystemRole.USER), Instant.now()).split("\\.");
		String forged = part[0] + "." + part[1].substring(0, part[1].length() - 2) + "AA." + part[2];

		assertThatThrownBy(() -> decoder.decode(forged)).isInstanceOf(JwtException.class);
	}

	@Test
	void turnTheRoleClaimIntoARoleAuthority() {
		Jwt jwt = decoder.decode(service.createAccessToken(user(SystemRole.ADMIN), Instant.now()));

		AbstractAuthenticationToken authentication = config.jwtAuthenticationConverter().convert(jwt);

		assertThat(authentication.getAuthorities()).extracting(Object::toString).contains("ROLE_ADMIN").doesNotContain("ROLE_USER");
	}
}
