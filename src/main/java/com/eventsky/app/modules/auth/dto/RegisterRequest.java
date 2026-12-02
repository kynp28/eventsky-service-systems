package com.eventsky.app.modules.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
		@Schema(description = "อีเมลที่ใช้ล็อกอิน ระบบเก็บเป็นตัวพิมพ์เล็ก", example = "somchai@example.com")
		@NotBlank @Email @Size(max = 255) String email,

		@Schema(description = "อย่างน้อย 8 ตัว มีตัวอักษรและตัวเลข และไม่เกิน 72 bytes", example = "Passw0rd!")
		@NotBlank @Size(min = 8, max = 72) @Pattern(regexp = "^(?=.*\\p{L})(?=.*\\d).*$", message = "must contain a letter and a digit")
		String password,

		@Schema(description = "ชื่อ-นามสกุล", example = "Somchai Jaidee")
		@NotBlank @Size(max = 150) String fullName,

		@Schema(description = "เบอร์โทร เป็นตัวเลข อาจมี + - หรือช่องว่าง (ไม่บังคับ)", example = "0812345678")
		@Size(max = 20) @Pattern(regexp = "^[0-9+\\- ]*$", message = "must contain only digits, +, - or spaces") String phone,

		@Schema(description = "ยินยอมตาม PDPA ต้องเป็น true", example = "true")
		@NotNull @AssertTrue(message = "must be accepted") Boolean pdpaConsent,

		@Schema(description = "รับข้อความการตลาด ไม่ส่งถือว่า false", example = "false")
		Boolean marketingOptIn) {
}
