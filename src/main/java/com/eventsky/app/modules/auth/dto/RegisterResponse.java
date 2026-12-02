package com.eventsky.app.modules.auth.dto;

import com.eventsky.app.modules.user.constants.UserStatus;
import com.eventsky.app.modules.user.entity.UserEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

public record RegisterResponse(
		@Schema(description = "id ของผู้ใช้ที่สร้างใหม่") UUID userId,
		@Schema(description = "เป็น PENDING_VERIFICATION จนกว่าจะยืนยันอีเมล", example = "PENDING_VERIFICATION") UserStatus status) {

	public static RegisterResponse from(UserEntity user) {
		return new RegisterResponse(user.getId(), user.getStatus());
	}
}
