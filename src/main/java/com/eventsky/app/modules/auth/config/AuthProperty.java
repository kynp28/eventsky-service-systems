package com.eventsky.app.modules.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * verificationUrl is the front-end page that receives the token; the token is appended to it.
 */
@ConfigurationProperties(prefix = "eventsky.auth")
public record AuthProperty(
		@DefaultValue("http://localhost:3000/verify-email?token=") String verificationUrl,
		@DefaultValue("24h") Duration verificationTtl) {
}
