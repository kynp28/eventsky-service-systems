package com.eventsky.app.modules.auth.dto;

import com.eventsky.app.modules.user.constants.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

public record RegisterResponse(
		@Schema(description = "New user id") UUID userId,
		@Schema(description = "Always PENDING_VERIFICATION until the email is verified", example = "PENDING_VERIFICATION") UserStatus status) {
}
