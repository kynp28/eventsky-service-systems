package com.eventsky.app.common.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

/**
 * HMAC-SHA256 check for a webhook body. It does not know any gateway: the caller passes the secret, the raw body and the
 * signature header value. A blank secret never validates, because an HMAC with an empty key is trivial to forge.
 */
public final class WebhookSignature {

	private static final String ALGORITHM = "HmacSHA256";
	private static final String PREFIX = "sha256=";

	private WebhookSignature() {
	}

	public static boolean isValid(String secret, byte[] payload, String signature) {
		if (secret == null || secret.isBlank() || signature == null || signature.isBlank()) {
			return false;
		}
		String expected = hmacHex(secret, payload);
		String provided = signature.trim().toLowerCase(Locale.ROOT);
		if (provided.startsWith(PREFIX)) {
			provided = provided.substring(PREFIX.length());
		}
		return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), provided.getBytes(StandardCharsets.UTF_8));
	}

	private static String hmacHex(String secret, byte[] payload) {
		try {
			Mac mac = Mac.getInstance(ALGORITHM);
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
			return HexFormat.of().formatHex(mac.doFinal(payload));
		} catch (GeneralSecurityException ex) {
			throw new IllegalStateException(ALGORITHM + " is required by the JDK", ex);
		}
	}
}
