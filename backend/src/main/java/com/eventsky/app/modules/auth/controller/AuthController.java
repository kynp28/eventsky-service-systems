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
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "สมัครสมาชิก ยืนยันอีเมล และเข้า/ออกจากระบบ (register, verify-email, resend-verification, login, refresh เป็นสาธารณะ ส่วน logout ต้องล็อกอิน)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
@PreAuthorize("permitAll()")
public class AuthController {

	private final AuthService authService;

	@Operation(summary = "สมัครสมาชิก",
			description = "สร้างบัญชีสถานะ PENDING_VERIFICATION และใส่อีเมลยืนยันลงคิว ต้องส่ง pdpaConsent เป็น true "
					+ "รหัสผ่านอย่างน้อย 8 ตัว มีตัวอักษรและตัวเลข อีเมลถูกเก็บเป็นตัวพิมพ์เล็ก สิทธิ์: สาธารณะ")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "สร้างบัญชีสำเร็จ"),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "EMAIL_ALREADY_EXISTS: อีเมลนี้มีบัญชีแล้ว (ถ้ายังไม่ยืนยันให้ใช้ resend-verification)")
	})
	@PostMapping("/register")
	public ResponseEntity<ApiResponse<RegisterResponse>> register(@Valid @RequestBody RegisterRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(authService.register(request)));
	}

	@Operation(summary = "ยืนยันอีเมล",
			description = "เปลี่ยนบัญชีเป็น ACTIVE ด้วย token จากลิงก์ในอีเมล token ใช้ได้ครั้งเดียวและหมดอายุใน 24 ชั่วโมง สิทธิ์: สาธารณะ")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "ยืนยันสำเร็จ บัญชีเป็น ACTIVE"),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "VALIDATION_ERROR ไม่ส่ง token หรือ TOKEN_INVALID_OR_EXPIRED token ไม่รู้จัก หมดอายุ หรือถูกใช้แล้ว")
	})
	@PostMapping("/verify-email")
	public ApiResponse<VerifyEmailResponse> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
		return ApiResponse.ok(authService.verifyEmail(request));
	}

	@Operation(summary = "ส่งอีเมลยืนยันซ้ำ",
			description = "ตอบ 200 เสมอไม่ว่าอีเมลจะมีบัญชีหรือไม่ เพื่อไม่ให้เดาได้ว่าใครสมัครไว้ ส่งซ้ำได้ 3 ครั้งต่อชั่วโมงต่อบัญชี สิทธิ์: สาธารณะ")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "รับคำขอแล้ว"),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429",
					description = "RATE_LIMITED: ส่งซ้ำเกิน 3 ครั้งใน 1 ชั่วโมง ดูเวลารอใน header Retry-After")
	})
	@PostMapping("/resend-verification")
	public ApiResponse<Void> resendVerification(@Valid @RequestBody ResendVerificationRequest request) {
		authService.resendVerification(request);
		return ApiResponse.ok(null);
	}
}
