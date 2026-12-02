package com.eventsky.app.common.security;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class Sha256Test {

	@Test
	void matchTheKnownVectorForAbc() {
		assertThat(Sha256.hex("abc")).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
	}

	@Test
	void matchTheKnownVectorForEmptyInput() {
		assertThat(Sha256.hex("")).isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
		assertThat(Sha256.hex(new byte[0])).isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
	}

	@Test
	void hashTextAsUtf8Bytes() {
		assertThat(Sha256.hex("é")).isEqualTo(Sha256.hex(new byte[] {(byte) 0xC3, (byte) 0xA9}));
		assertThat(Sha256.hex("token")).isEqualTo(Sha256.hex("token".getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void returnSixtyFourLowerCaseHexCharactersAndDifferentInputGiveDifferentHash() {
		assertThat(Sha256.hex("token-1")).matches("[0-9a-f]{64}").isNotEqualTo(Sha256.hex("token-2"));
	}
}
