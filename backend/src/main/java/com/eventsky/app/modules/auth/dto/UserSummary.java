package com.eventsky.app.modules.auth.dto;

import com.eventsky.app.modules.user.constant.SystemRole;
import com.eventsky.app.modules.user.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

public record UserSummary(
		@Schema(description = "id ของผู้ใช้") UUID id,
		@Schema(description = "ชื่อ-นามสกุล", example = "Somchai Jaidee") String fullName,
		@Schema(description = "บทบาทในระบบ", example = "USER") SystemRole systemRole) {

	public static UserSummary from(User user) {
		return new UserSummary(user.getId(), user.getFullName(), user.getSystemRole());
	}
}
