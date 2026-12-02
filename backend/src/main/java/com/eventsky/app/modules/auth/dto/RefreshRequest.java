package com.eventsky.app.modules.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshRequest(
		@Schema(description = "refresh token ที่ได้จาก login หรือการ refresh ครั้งก่อน ใช้ได้ครั้งเดียว", example = "kR4x...")
		@NotBlank @Size(max = 200) String refreshToken) {
}
