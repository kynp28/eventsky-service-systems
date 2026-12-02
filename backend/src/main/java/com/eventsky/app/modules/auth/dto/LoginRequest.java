package com.eventsky.app.modules.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
		@Schema(description = "อีเมลที่ใช้สมัคร", example = "somchai@example.com")
		@NotBlank @Email @Size(max = 255) String email,

		@Schema(description = "รหัสผ่าน", example = "Passw0rd!")
		@NotBlank @Size(max = 128) String password) {
}
