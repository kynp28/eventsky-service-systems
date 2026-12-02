package com.eventsky.app.modules.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResendVerificationRequest(
		@Schema(description = "Email the account was registered with", example = "somchai@example.com")
		@NotBlank @Email @Size(max = 255) String email) {
}
