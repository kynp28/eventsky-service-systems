package com.eventsky.app.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

@ConfigurationProperties(prefix = "eventsky.cors")
public record CorsProperty(@DefaultValue List<String> allowedOrigin) {

	public CorsProperty {
		allowedOrigin = allowedOrigin == null ? List.of() : allowedOrigin.stream().map(String::trim).filter(origin -> !origin.isEmpty()).toList();
		if (allowedOrigin.contains("*")) {
			throw new IllegalArgumentException("eventsky.cors.allowed-origin must list exact origins, not *");
		}
	}
}
