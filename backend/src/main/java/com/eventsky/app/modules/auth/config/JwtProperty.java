package com.eventsky.app.modules.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Settings of the login tokens. The secret signs the access token (HS256), so it must be long and private; the app does not start
 * without a secret of at least 32 bytes, which keeps a forgotten JWT_SECRET from running with a guessable key.
 */
@ConfigurationProperties(prefix = "eventsky.jwt")
public record JwtProperty(
		String secret,
		@DefaultValue("15m") Duration accessTokenTtl,
		@DefaultValue("7d") Duration refreshTokenTtl) {

	static final int SECRET_MIN_BYTE = 32;

	public JwtProperty {
		if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < SECRET_MIN_BYTE) {
			throw new IllegalArgumentException("eventsky.jwt.secret (JWT_SECRET) must be set to at least " + SECRET_MIN_BYTE + " characters");
		}
	}
}
