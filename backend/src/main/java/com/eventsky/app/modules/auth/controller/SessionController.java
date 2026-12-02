package com.eventsky.app.modules.auth.controller;

import com.eventsky.app.common.response.ApiResponse;
import com.eventsky.app.modules.auth.dto.LoginRequest;
import com.eventsky.app.modules.auth.dto.LogoutRequest;
import com.eventsky.app.modules.auth.dto.RefreshRequest;
import com.eventsky.app.modules.auth.dto.TokenResponse;
import com.eventsky.app.modules.auth.service.SessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Auth", description = "สมัครสมาชิก ยืนยันอีเมล และเข้า/ออกจากระบบ (register, verify-email, resend-verification, login, refresh เป็นสาธารณะ ส่วน logout ต้องล็อกอิน)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
@PreAuthorize("permitAll()")
public class SessionController {

	private final SessionService sessionService;

	@Operation(summary = "ล็อกอิน",
			description = "ตรวจอีเมลและรหัสผ่าน แล้วออก access token (JWT อายุ 15 นาที) กับ refresh token (อายุ 7 วัน ใช้ได้ครั้งเดียว) "
					+ "รหัสผ่านผิดครบ 5 ครั้งติดกันล็อกบัญชี 15 นาที สิทธิ์: สาธารณะ")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "ล็อกอินสำเร็จ"),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
					description = "INVALID_CREDENTIALS: อีเมลหรือรหัสผ่านไม่ถูกต้อง (ตอบเหมือนกันทั้งสองกรณี)"),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
					description = "ACCOUNT_LOCKED ถูกล็อก 15 นาที, EMAIL_NOT_VERIFIED ยังไม่ยืนยันอีเมล หรือ ACCOUNT_SUSPENDED บัญชีถูกระงับ")
	})
	@PostMapping("/login")
	public ApiResponse<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
		return ApiResponse.ok(sessionService.login(request));
	}

	@Operation(summary = "ต่ออายุ token",
			description = "แลก refresh token เป็นคู่ token ใหม่ (rotation) token เดิมใช้ไม่ได้อีก ถ้านำ token ที่ใช้แล้วมาใช้ซ้ำ "
					+ "ทั้ง session จะถูกเพิกถอนและต้องล็อกอินใหม่ สิทธิ์: สาธารณะ")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "ได้คู่ token ใหม่"),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
					description = "TOKEN_INVALID_OR_EXPIRED ไม่รู้จักหรือหมดอายุ หรือ REFRESH_TOKEN_REUSED ใช้ซ้ำ ทั้ง session ถูกเพิกถอน"),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "บัญชีถูกระงับหรือยังไม่ยืนยัน")
	})
	@PostMapping("/refresh")
	public ApiResponse<TokenResponse> refresh(@Valid @RequestBody RefreshRequest request) {
		return ApiResponse.ok(sessionService.refresh(request));
	}

	@Operation(summary = "ออกจากระบบ",
			description = "เพิกถอน session ของ refresh token ที่ส่งมา (ต้องเป็นของผู้ใช้ที่ล็อกอินอยู่) access token ที่ออกไปแล้วยังใช้ได้จนครบอายุ "
					+ "ตอบ 200 เสมอแม้ token ไม่รู้จัก สิทธิ์: ผู้ที่ล็อกอินแล้ว")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "ออกจากระบบแล้ว")
	})
	@PostMapping("/logout")
	@PreAuthorize("isAuthenticated()")
	public ApiResponse<Void> logout(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody LogoutRequest request) {
		sessionService.logout(UUID.fromString(jwt.getSubject()), request);
		return ApiResponse.ok(null);
	}
}
