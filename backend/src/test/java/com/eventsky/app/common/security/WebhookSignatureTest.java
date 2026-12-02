package com.eventsky.app.common.security;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The vector is test case 2 of RFC 4231: key "Jefe", data "what do ya want for nothing?".
 */
class WebhookSignatureTest {

	private static final String SECRET = "Jefe";
	private static final byte[] PAYLOAD = "what do ya want for nothing?".getBytes(StandardCharsets.UTF_8);
	private static final String SIGNATURE = "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843";

	@Test
	void acceptTheRfcVector() {
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, SIGNATURE)).isTrue();
	}

	@Test
	void acceptUpperCaseHexSchemePrefixAndSurroundingSpace() {
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, SIGNATURE.toUpperCase())).isTrue();
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, "sha256=" + SIGNATURE)).isTrue();
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, "SHA256=" + SIGNATURE.toUpperCase())).isTrue();
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, "  " + SIGNATURE + "\n")).isTrue();
	}

	@Test
	void rejectAWrongSecretOrATamperedPayload() {
		assertThat(WebhookSignature.isValid("jefe", PAYLOAD, SIGNATURE)).isFalse();
		assertThat(WebhookSignature.isValid(SECRET, "what do ya want for nothing!".getBytes(StandardCharsets.UTF_8), SIGNATURE)).isFalse();
	}

	@Test
	void rejectATruncatedExtendedOrGarbageSignature() {
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, SIGNATURE.substring(1))).isFalse();
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, SIGNATURE + "00")).isFalse();
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, "not a signature")).isFalse();
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, "sha256=")).isFalse();
	}

	@Test
	void rejectAMissingOrBlankSignature() {
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, null)).isFalse();
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, "")).isFalse();
		assertThat(WebhookSignature.isValid(SECRET, PAYLOAD, "   ")).isFalse();
	}

	@Test
	void neverValidateWithABlankSecretEvenIfTheSignatureLooksRight() {
		assertThat(WebhookSignature.isValid(null, PAYLOAD, SIGNATURE)).isFalse();
		assertThat(WebhookSignature.isValid("", PAYLOAD, SIGNATURE)).isFalse();
		assertThat(WebhookSignature.isValid("   ", PAYLOAD, SIGNATURE)).isFalse();
	}
}
