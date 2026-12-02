package com.eventsky.app.common.security;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebhookPropertyTest {

	@Test
	void allowAnyAddressWhenNoRangeIsConfigured() {
		WebhookProperty property = new WebhookProperty("secret", List.of());

		assertThat(property.isIpAllowed("203.0.113.9")).isTrue();
		assertThat(property.isIpAllowed("2001:db8::1")).isTrue();
	}

	@Test
	void allowOnlyTheListedAddressAndCidrRange() {
		WebhookProperty property = new WebhookProperty("secret", List.of("203.0.113.7", "198.51.100.0/24"));

		assertThat(property.isIpAllowed("203.0.113.7")).isTrue();
		assertThat(property.isIpAllowed("198.51.100.200")).isTrue();
		assertThat(property.isIpAllowed("203.0.113.8")).isFalse();
		assertThat(property.isIpAllowed("198.51.101.1")).isFalse();
	}

	@Test
	void trimEntriesAndDropBlankOnes() {
		WebhookProperty property = new WebhookProperty("secret", List.of(" 10.0.0.1 ", "", "   "));

		assertThat(property.allowedIp()).containsExactly("10.0.0.1");
		assertThat(property.isIpAllowed("10.0.0.2")).isFalse();
	}

	@Test
	void failAtStartupOnAMalformedRange() {
		assertThatThrownBy(() -> new WebhookProperty("secret", List.of("10.0.0.0/abc"))).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void keepTheSecretOutOfTheStringFormSoALogLineCannotLeakIt() {
		String text = new WebhookProperty("top-secret-value", List.of("10.0.0.1")).toString();

		assertThat(text).doesNotContain("top-secret-value").contains("10.0.0.1");
	}

	@Test
	void treatAMissingSecretAndListAsEmpty() {
		WebhookProperty property = new WebhookProperty(null, null);

		assertThat(property.secret()).isEmpty();
		assertThat(property.allowedIp()).isEmpty();
	}
}
