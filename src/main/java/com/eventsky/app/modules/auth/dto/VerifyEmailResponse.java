package com.eventsky.app.modules.auth.dto;

import com.eventsky.app.modules.user.constants.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

public record VerifyEmailResponse(
		@Schema(description = "Verified user id") UUID userId,
		@Schema(description = "ACTIVE after a successful verification", example = "ACTIVE") UserStatus status) {
}
