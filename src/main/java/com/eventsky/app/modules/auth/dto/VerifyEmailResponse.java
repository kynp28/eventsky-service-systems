package com.eventsky.app.modules.auth.dto;

import com.eventsky.app.modules.user.constants.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

public record VerifyEmailResponse(
		@Schema(description = "id ของผู้ใช้ที่ยืนยันแล้ว") UUID userId,
		@Schema(description = "เป็น ACTIVE หลังยืนยันสำเร็จ", example = "ACTIVE") UserStatus status) {
}
