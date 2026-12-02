package com.eventsky.app.modules.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
		@Schema(description = "Email used to sign in; stored in lower case", example = "somchai@example.com")
		@NotBlank @Email @Size(max = 255) String email,

		@Schema(description = "At least 8 characters with a letter and a digit, at most 72 bytes", example = "Passw0rd!")
		@NotBlank @Size(min = 8, max = 72) @Pattern(regexp = "^(?=.*\\p{L})(?=.*\\d).*$", message = "must contain a letter and a digit")
		String password,

		@Schema(description = "Full name", example = "Somchai Jaidee")
		@NotBlank @Size(max = 150) String fullName,

		@Schema(description = "Phone number, digits with an optional leading + or dashes", example = "0812345678")
		@Size(max = 20) @Pattern(regexp = "^[0-9+\\- ]*$", message = "must contain only digits, +, - or spaces") String phone,

		@Schema(description = "PDPA consent; must be true", example = "true")
		@NotNull @AssertTrue(message = "must be accepted") Boolean pdpaConsent,

		@Schema(description = "Accept marketing messages; false when omitted", example = "false")
		Boolean marketingOptIn) {
}
