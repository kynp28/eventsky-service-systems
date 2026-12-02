package com.eventsky.app.modules.auth.service;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.modules.auth.config.AuthProperty;
import com.eventsky.app.modules.auth.dto.RegisterRequest;
import com.eventsky.app.modules.auth.dto.RegisterResponse;
import com.eventsky.app.modules.auth.dto.ResendVerificationRequest;
import com.eventsky.app.modules.auth.dto.VerifyEmailRequest;
import com.eventsky.app.modules.auth.dto.VerifyEmailResponse;
import com.eventsky.app.modules.notification.constants.NotificationType;
import com.eventsky.app.modules.notification.service.NotificationService;
import com.eventsky.app.modules.user.constants.UserStatus;
import com.eventsky.app.modules.user.entity.UserEntity;
import com.eventsky.app.modules.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The order of the steps; what each step does is tested in UserServiceTest and VerificationTokenServiceTest. */
class AuthServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
	private static final String URL = "https://app.example.com/verify-email?token=";

	private final UserService userService = mock(UserService.class);
	private final VerificationTokenService tokenService = mock(VerificationTokenService.class);
	private final NotificationService notificationService = mock(NotificationService.class);
	private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
	private AuthService service;

	@BeforeEach
	void setUp() {
		when(passwordEncoder.encode(anyString())).thenReturn("{bcrypt}hash");
		when(tokenService.issue(any(UUID.class), eq(NOW))).thenReturn("raw-token");
		service = new AuthService(userService, tokenService, notificationService, passwordEncoder,
				new AuthProperty(URL, Duration.ofHours(24)), Clock.fixed(NOW, ZoneOffset.UTC));
	}

	private static UserEntity user(UserStatus status) {
		UserEntity user = UserEntity.register("somchai@example.com", "{bcrypt}hash", "Somchai", null, false, NOW);
		ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(user, "status", status);
		return user;
	}

	private static RegisterRequest request(String password, String phone, Boolean marketingOptIn) {
		return new RegisterRequest("Somchai@Example.com", password, "  Somchai Jaidee ", phone, true, marketingOptIn);
	}

	// register

	@Test
	void registerCreatesTheUserWithAHashedPasswordAndCleanedInput() {
		UserEntity created = user(UserStatus.PENDING_VERIFICATION);
		when(userService.createPendingUser(anyString(), anyString(), anyString(), any(), anyBoolean(), any())).thenReturn(created);

		RegisterResponse response = service.register(request("Passw0rd!", "  ", null));

		verify(passwordEncoder).encode("Passw0rd!");
		verify(userService).createPendingUser("Somchai@Example.com", "{bcrypt}hash", "Somchai Jaidee", null, false, NOW);
		assertThat(response.userId()).isEqualTo(created.getId());
		assertThat(response.status()).isEqualTo(UserStatus.PENDING_VERIFICATION);
	}

	@Test
	void registerPassesThePhoneAndTheMarketingChoiceThrough() {
		when(userService.createPendingUser(anyString(), anyString(), anyString(), any(), anyBoolean(), any()))
				.thenReturn(user(UserStatus.PENDING_VERIFICATION));

		service.register(request("Passw0rd!", " 0812345678 ", true));

		verify(userService).createPendingUser("Somchai@Example.com", "{bcrypt}hash", "Somchai Jaidee", "0812345678", true, NOW);
	}

	@Test
	void registerQueuesTheEmailWithTheLinkAndTheRawToken() {
		UserEntity created = user(UserStatus.PENDING_VERIFICATION);
		when(userService.createPendingUser(anyString(), anyString(), anyString(), isNull(), anyBoolean(), any())).thenReturn(created);

		service.register(request("Passw0rd!", null, null));

		ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
		verify(tokenService).issue(created.getId(), NOW);
		verify(notificationService).queueEmail(eq(created.getId()), eq(NotificationType.EMAIL_VERIFICATION), eq("somchai@example.com"),
				anyString(), body.capture());
		assertThat(body.getValue()).contains(URL + "raw-token").contains("24 hours");
	}

	@Test
	void registerStopsWithoutATokenOrEmailWhenTheEmailIsTaken() {
		when(userService.createPendingUser(anyString(), anyString(), anyString(), any(), anyBoolean(), any()))
				.thenThrow(new BusinessException(HttpStatus.CONFLICT, "taken", "EMAIL_ALREADY_EXISTS"));

		assertThatThrownBy(() -> service.register(request("Passw0rd!", null, null)))
				.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getCode()).isEqualTo("EMAIL_ALREADY_EXISTS"));
		verifyNoInteractions(tokenService, notificationService);
	}

	@Test
	void registerRejectsAPasswordLongerThan72BytesBeforeTouchingAnything() {
		String thaiPassword = "รหัสผ่าน1".repeat(5);

		assertThatThrownBy(() -> service.register(request(thaiPassword, null, null)))
				.isInstanceOfSatisfying(BusinessException.class, ex -> {
					assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
					assertThat(ex.getCode()).isEqualTo("VALIDATION_ERROR");
				});
		verifyNoInteractions(userService, passwordEncoder, tokenService, notificationService);
	}

	// verify email

	@Test
	void verifyActivatesTheUserOfTheSpentToken() {
		UserEntity pending = user(UserStatus.PENDING_VERIFICATION);
		when(tokenService.consume("raw-token", NOW)).thenReturn(pending.getId());
		when(userService.findPendingById(pending.getId())).thenReturn(Optional.of(pending));

		VerifyEmailResponse response = service.verifyEmail(new VerifyEmailRequest("raw-token"));

		assertThat(pending.getStatus()).isEqualTo(UserStatus.ACTIVE);
		assertThat(pending.getEmailVerifiedAt()).isEqualTo(NOW);
		assertThat(response.userId()).isEqualTo(pending.getId());
		assertThat(response.status()).isEqualTo(UserStatus.ACTIVE);
	}

	@Test
	void verifyRejectsATokenWhoseAccountIsNoLongerWaitingForVerification() {
		UUID userId = UUID.randomUUID();
		when(tokenService.consume("raw-token", NOW)).thenReturn(userId);
		when(userService.findPendingById(userId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.verifyEmail(new VerifyEmailRequest("raw-token")))
				.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getCode()).isEqualTo("TOKEN_INVALID_OR_EXPIRED"));
	}

	@Test
	void verifyStopsWhenTheTokenIsInvalid() {
		when(tokenService.consume("bad", NOW)).thenThrow(VerificationTokenService.invalidToken());

		assertThatThrownBy(() -> service.verifyEmail(new VerifyEmailRequest("bad")))
				.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getCode()).isEqualTo("TOKEN_INVALID_OR_EXPIRED"));
		verifyNoInteractions(userService);
	}

	// resend

	@Test
	void resendDoesNothingForAnEmailThatIsNotWaitingForVerification() {
		when(userService.findPendingByEmail("nobody@example.com")).thenReturn(Optional.empty());

		service.resendVerification(new ResendVerificationRequest("nobody@example.com"));

		verifyNoInteractions(tokenService, notificationService);
	}

	@Test
	void resendChecksTheLimitThenQueuesANewEmail() {
		UserEntity pending = user(UserStatus.PENDING_VERIFICATION);
		when(userService.findPendingByEmail("somchai@example.com")).thenReturn(Optional.of(pending));

		service.resendVerification(new ResendVerificationRequest("somchai@example.com"));

		verify(tokenService).ensureResendAllowed(pending.getId(), NOW);
		verify(tokenService).issue(pending.getId(), NOW);
		verify(notificationService).queueEmail(eq(pending.getId()), eq(NotificationType.EMAIL_VERIFICATION), eq("somchai@example.com"),
				anyString(), anyString());
	}

	@Test
	void resendQueuesNothingWhenTheLimitIsReached() {
		UserEntity pending = user(UserStatus.PENDING_VERIFICATION);
		when(userService.findPendingByEmail("somchai@example.com")).thenReturn(Optional.of(pending));
		doThrow(BusinessException.tooManyRequests("slow down", 600)).when(tokenService).ensureResendAllowed(pending.getId(), NOW);

		assertThatThrownBy(() -> service.resendVerification(new ResendVerificationRequest("somchai@example.com")))
				.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getRetryAfterSecond()).isEqualTo(600L));
		verify(tokenService, never()).issue(any(), any());
		verifyNoInteractions(notificationService);
	}
}
