package com.eventsky.app.modules.auth.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtPropertyTest {

	@Test
	void refuseToStartWithoutASecret() {
		assertThatThrownBy(() -> new JwtProperty(null, Duration.ofMinutes(15), Duration.ofDays(7)))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("JWT_SECRET");
		assertThatThrownBy(() -> new JwtProperty("", Duration.ofMinutes(15), Duration.ofDays(7))).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void refuseASecretShorterThan32Bytes() {
		assertThatThrownBy(() -> new JwtProperty("short-secret", Duration.ofMinutes(15), Duration.ofDays(7)))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void acceptA32ByteSecret() {
		JwtProperty property = new JwtProperty("0123456789abcdef0123456789abcdef", Duration.ofMinutes(15), Duration.ofDays(7));

		assertThat(property.accessTokenTtl()).isEqualTo(Duration.ofMinutes(15));
		assertThat(property.refreshTokenTtl()).isEqualTo(Duration.ofDays(7));
	}
}
