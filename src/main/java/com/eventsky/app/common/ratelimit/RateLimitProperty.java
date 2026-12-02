package com.eventsky.app.common.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "eventsky.rate-limit")
public record RateLimitProperty(
		@DefaultValue("true") boolean enabled,
		@DefaultValue("60") int publicSearchPerMinute,
		@DefaultValue("10") int authPerMinute,
		@DefaultValue("300") int defaultPerMinute) {

	public RateLimitProperty {
		if (publicSearchPerMinute < 1 || authPerMinute < 1 || defaultPerMinute < 1) {
			throw new IllegalArgumentException("eventsky.rate-limit.*-per-minute must be at least 1");
		}
	}

	public int limitOf(RateLimitCategory category) {
		return switch (category) {
			case AUTH -> authPerMinute;
			case PUBLIC_SEARCH -> publicSearchPerMinute;
			case DEFAULT -> defaultPerMinute;
		};
	}
}
