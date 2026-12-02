package com.eventsky.app.modules.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record TokenResponse(
		@Schema(description = "access token (JWT) ส่งใน header Authorization: Bearer อายุ 15 นาที") String accessToken,
		@Schema(description = "refresh token ใช้แลก access token ใหม่ อายุ 7 วัน ใช้ได้ครั้งเดียว") String refreshToken,
		@Schema(description = "ชนิดของ token", example = "Bearer") String tokenType,
		@Schema(description = "จำนวนวินาทีที่ access token ใช้ได้", example = "900") long expiresIn,
		@Schema(description = "ข้อมูลผู้ใช้ที่ล็อกอิน") UserSummary user) {

	public static TokenResponse of(String accessToken, String refreshToken, long expiresIn, UserSummary user) {
		return new TokenResponse(accessToken, refreshToken, "Bearer", expiresIn, user);
	}
}
