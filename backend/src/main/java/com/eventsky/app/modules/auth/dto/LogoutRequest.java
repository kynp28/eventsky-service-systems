package com.eventsky.app.modules.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LogoutRequest(
		@Schema(description = "refresh token ของ session ที่ต้องการออกจากระบบ", example = "kR4x...")
		@NotBlank @Size(max = 200) String refreshToken) {
}
