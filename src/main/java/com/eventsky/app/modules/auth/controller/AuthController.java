package com.eventsky.app.modules.auth.controller;

import com.eventsky.app.common.response.ApiResponse;
import com.eventsky.app.modules.auth.dto.RegisterRequest;
import com.eventsky.app.modules.auth.dto.RegisterResponse;
import com.eventsky.app.modules.auth.dto.ResendVerificationRequest;
import com.eventsky.app.modules.auth.dto.VerifyEmailRequest;
import com.eventsky.app.modules.auth.dto.VerifyEmailResponse;
import com.eventsky.app.modules.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "Sign-up and email verification")
@RestController
@RequestMapping("/api/v1/auth")
@PreAuthorize("permitAll()")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	@Operation(summary = "Sign up",
			description = "Creates an account in PENDING_VERIFICATION and queues the verification email. Public. pdpaConsent must be true.")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Account created"),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "EMAIL_ALREADY_EXISTS: the email already has an account")
	})
	@PostMapping("/register")
	public ResponseEntity<ApiResponse<RegisterResponse>> register(@Valid @RequestBody RegisterRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(authService.register(request)));
	}

	@Operation(summary = "Verify email",
			description = "Activates the account with the token from the email link. A token works once and expires after 24 hours. Public.")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Email verified, account is ACTIVE"),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "VALIDATION_ERROR for a missing token, or TOKEN_INVALID_OR_EXPIRED for an unknown, used or expired token")
	})
	@PostMapping("/verify-email")
	public ApiResponse<VerifyEmailResponse> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
		return ApiResponse.ok(authService.verifyEmail(request));
	}

	@Operation(summary = "Resend the verification email",
			description = "Always answers 200 so it cannot reveal which emails are registered. At most 3 resends per hour for one account. Public.")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Accepted"),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429",
					description = "RATE_LIMITED: more than 3 resends in an hour; see the Retry-After header")
	})
	@PostMapping("/resend-verification")
	public ApiResponse<Void> resendVerification(@Valid @RequestBody ResendVerificationRequest request) {
		authService.resendVerification(request);
		return ApiResponse.ok(null);
	}
}
