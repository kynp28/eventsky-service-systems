package com.eventsky.app.common.security;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CorsPropertyTest {

	@Test
	void keepExactOriginsInOrderAfterTrimming() {
		CorsProperty property = new CorsProperty(List.of(" https://app.example.com ", "http://localhost:3000"));

		assertThat(property.allowedOrigin()).containsExactly("https://app.example.com", "http://localhost:3000");
	}

	@Test
	void dropBlankEntriesSoAnUnsetEnvironmentVariableMeansNoOrigin() {
		assertThat(new CorsProperty(List.of("", "  ")).allowedOrigin()).isEmpty();
		assertThat(new CorsProperty(null).allowedOrigin()).isEmpty();
	}

	@Test
	void rejectAWildcardSoTheApplicationFailsToStart() {
		assertThatThrownBy(() -> new CorsProperty(List.of("*")))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("exact origins");
		assertThatThrownBy(() -> new CorsProperty(List.of("https://app.example.com", " * ")))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
