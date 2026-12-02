package com.eventsky.app.modules.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifyEmailRequest(
		@Schema(description = "Token from the link in the verification email", example = "pQ3x...")
		@NotBlank @Size(max = 200) String token) {
}
