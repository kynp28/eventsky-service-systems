package com.eventsky.app.modules.auth.service;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.common.security.Sha256;
import com.eventsky.app.modules.auth.config.AuthProperty;
import com.eventsky.app.modules.auth.constants.AuthTokenType;
import com.eventsky.app.modules.auth.dto.RegisterRequest;
import com.eventsky.app.modules.auth.dto.RegisterResponse;
import com.eventsky.app.modules.auth.dto.ResendVerificationRequest;
import com.eventsky.app.modules.auth.dto.VerifyEmailRequest;
import com.eventsky.app.modules.auth.dto.VerifyEmailResponse;
import com.eventsky.app.modules.auth.entity.AuthTokenEntity;
import com.eventsky.app.modules.auth.repository.AuthTokenRepository;
import com.eventsky.app.modules.notification.constants.NotificationType;
import com.eventsky.app.modules.notification.service.NotificationService;
import com.eventsky.app.modules.user.constants.UserStatus;
import com.eventsky.app.modules.user.entity.UserEntity;
import com.eventsky.app.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AuthServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
	private static final String URL = "https://app.example.com/verify-email?token=";

	private final UserRepository userRepository = mock(UserRepository.class);
	private final AuthTokenRepository authTokenRepository = mock(AuthTokenRepository.class);
	private final NotificationService notificationService = mock(NotificationService.class);
	private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
	private AuthService service;

	@BeforeEach
	void setUp() {
		when(passwordEncoder.encode(anyString())).thenReturn("{bcrypt}hash");
		when(userRepository.saveAndFlush(any(UserEntity.class))).thenAnswer(call -> {
			UserEntity user = call.getArgument(0);
			ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
			return user;
		});
		service = new AuthService(userRepository, authTokenRepository, notificationService, passwordEncoder,
				new AuthProperty(URL, Duration.ofHours(24)), Clock.fixed(NOW, ZoneOffset.UTC));
	}

	private static RegisterRequest request(String email, String password, String phone) {
		return new RegisterRequest(email, password, "  Somchai Jaidee ", phone, true, false);
	}

	private static UserEntity user(UserStatus status) {
		UserEntity user = UserEntity.register("somchai@example.com", "{bcrypt}hash", "Somchai", null, false, NOW);
		ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(user, "status", status);
		return user;
	}

	private static AuthTokenEntity token(UUID userId, String raw, Instant createdAt, Instant expiresAt, Instant usedAt) {
		AuthTokenEntity token = AuthTokenEntity.issue(userId, AuthTokenType.EMAIL_VERIFICATION, Sha256.hex(raw), expiresAt);
		ReflectionTestUtils.setField(token, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(token, "createdAt", createdAt);
		ReflectionTestUtils.setField(token, "usedAt", usedAt);
		return token;
	}

	private static void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, HttpStatus status, String code) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, ex -> {
			assertThat(ex.getStatus()).isEqualTo(status);
			assertThat(ex.getCode()).isEqualTo(code);
		});
	}

	// register

	@Test
	void registerCreatesAPendingUserWithTheNormalizedEmailAndAHashedPassword() {
		RegisterResponse response = service.register(request("  Somchai@Example.COM ", "Passw0rd!", "  "));

		ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
		verify(userRepository).saveAndFlush(saved.capture());
		UserEntity user = saved.getValue();
		assertThat(user.getEmail()).isEqualTo("somchai@example.com");
		assertThat(user.getPasswordHash()).isEqualTo("{bcrypt}hash");
		assertThat(user.getFullName()).isEqualTo("Somchai Jaidee");
		assertThat(user.getPhone()).isNull();
		assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
		assertThat(user.getPdpaConsentedAt()).isEqualTo(NOW);
		assertThat(response.status()).isEqualTo(UserStatus.PENDING_VERIFICATION);
		assertThat(response.userId()).isEqualTo(user.getId());
		verify(passwordEncoder).encode("Passw0rd!");
	}

	@Test
	void registerStoresOnlyTheHashOfTheTokenAndEmailsTheRawToken() {
		service.register(request("somchai@example.com", "Passw0rd!", "0812345678"));

		ArgumentCaptor<AuthTokenEntity> savedToken = ArgumentCaptor.forClass(AuthTokenEntity.class);
		verify(authTokenRepository).save(savedToken.capture());
		ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
		verify(notificationService).queueEmail(any(UUID.class), eq(NotificationType.EMAIL_VERIFICATION), eq("somchai@example.com"),
				anyString(), body.capture());
		String raw = body.getValue().substring(body.getValue().indexOf(URL) + URL.length()).lines().findFirst().orElseThrow();
		assertThat(raw).hasSize(43);
		assertThat(savedToken.getValue().getTokenHash()).isEqualTo(Sha256.hex(raw)).isNotEqualTo(raw);
		assertThat(savedToken.getValue().getType()).isEqualTo(AuthTokenType.EMAIL_VERIFICATION);
		assertThat(savedToken.getValue().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
		assertThat(body.getValue()).contains("24 hours");
	}

	@Test
	void registerIssuesADifferentTokenEachTime() {
		service.register(request("a@example.com", "Passw0rd!", null));
		service.register(request("b@example.com", "Passw0rd!", null));

		ArgumentCaptor<AuthTokenEntity> savedToken = ArgumentCaptor.forClass(AuthTokenEntity.class);
		verify(authTokenRepository, org.mockito.Mockito.times(2)).save(savedToken.capture());
		assertThat(savedToken.getAllValues().get(0).getTokenHash()).isNotEqualTo(savedToken.getAllValues().get(1).getTokenHash());
	}

	@Test
	void registerRejectsAnEmailThatAlreadyHasAnAccount() {
		when(userRepository.existsByEmail("somchai@example.com")).thenReturn(true);

		assertRejected(() -> service.register(request("Somchai@example.com", "Passw0rd!", null)), HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS");
		verify(userRepository, never()).saveAndFlush(any());
		verifyNoInteractions(authTokenRepository, notificationService);
	}

	@Test
	void registerReportsTheSameConflictWhenTwoSignUpsRaceOnTheUniqueIndex() {
		when(userRepository.saveAndFlush(any(UserEntity.class))).thenThrow(new DataIntegrityViolationException("duplicate key"));

		assertRejected(() -> service.register(request("somchai@example.com", "Passw0rd!", null)), HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS");
		verifyNoInteractions(authTokenRepository, notificationService);
	}

	@Test
	void registerRejectsAPasswordLongerThan72Bytes() {
		String thaiPassword = "รหัสผ่าน1".repeat(5);

		assertRejected(() -> service.register(request("somchai@example.com", thaiPassword, null)), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
		verifyNoInteractions(userRepository, passwordEncoder);
	}

	// verify email

	@Test
	void verifyActivatesTheUserAndConsumesTheToken() {
		UserEntity user = user(UserStatus.PENDING_VERIFICATION);
		AuthTokenEntity token = token(user.getId(), "raw-token", NOW.minusSeconds(60), NOW.plusSeconds(3600), null);
		when(authTokenRepository.findByTokenHashAndType(Sha256.hex("raw-token"), AuthTokenType.EMAIL_VERIFICATION)).thenReturn(Optional.of(token));
		when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
		when(authTokenRepository.markUsed(token.getId(), NOW)).thenReturn(1);

		VerifyEmailResponse response = service.verifyEmail(new VerifyEmailRequest(" raw-token "));

		assertThat(response.status()).isEqualTo(UserStatus.ACTIVE);
		assertThat(response.userId()).isEqualTo(user.getId());
		assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
		assertThat(user.getEmailVerifiedAt()).isEqualTo(NOW);
	}

	@Test
	void verifyRejectsAnUnknownToken() {
		when(authTokenRepository.findByTokenHashAndType(anyString(), eq(AuthTokenType.EMAIL_VERIFICATION))).thenReturn(Optional.empty());

		assertRejected(() -> service.verifyEmail(new VerifyEmailRequest("nope")), HttpStatus.BAD_REQUEST, "TOKEN_INVALID_OR_EXPIRED");
		verify(authTokenRepository, never()).markUsed(any(), any());
	}

	@Test
	void verifyRejectsAnExpiredToken() {
		UserEntity user = user(UserStatus.PENDING_VERIFICATION);
		AuthTokenEntity token = token(user.getId(), "raw", NOW.minusSeconds(7200), NOW.minusSeconds(1), null);
		when(authTokenRepository.findByTokenHashAndType(Sha256.hex("raw"), AuthTokenType.EMAIL_VERIFICATION)).thenReturn(Optional.of(token));

		assertRejected(() -> service.verifyEmail(new VerifyEmailRequest("raw")), HttpStatus.BAD_REQUEST, "TOKEN_INVALID_OR_EXPIRED");
		assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
	}

	@Test
	void verifyRejectsATokenThatWasAlreadyUsed() {
		UserEntity user = user(UserStatus.PENDING_VERIFICATION);
		AuthTokenEntity token = token(user.getId(), "raw", NOW.minusSeconds(60), NOW.plusSeconds(3600), NOW.minusSeconds(30));
		when(authTokenRepository.findByTokenHashAndType(Sha256.hex("raw"), AuthTokenType.EMAIL_VERIFICATION)).thenReturn(Optional.of(token));

		assertRejected(() -> service.verifyEmail(new VerifyEmailRequest("raw")), HttpStatus.BAD_REQUEST, "TOKEN_INVALID_OR_EXPIRED");
	}

	@Test
	void verifyRejectsATokenWhoseAccountIsNoLongerWaitingForVerification() {
		for (UserStatus status : new UserStatus[] {UserStatus.ACTIVE, UserStatus.SUSPENDED, UserStatus.DEACTIVATED}) {
			UserEntity user = user(status);
			AuthTokenEntity token = token(user.getId(), "raw", NOW.minusSeconds(60), NOW.plusSeconds(3600), null);
			when(authTokenRepository.findByTokenHashAndType(Sha256.hex("raw"), AuthTokenType.EMAIL_VERIFICATION)).thenReturn(Optional.of(token));
			when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

			assertRejected(() -> service.verifyEmail(new VerifyEmailRequest("raw")), HttpStatus.BAD_REQUEST, "TOKEN_INVALID_OR_EXPIRED");
			assertThat(user.getStatus()).isEqualTo(status);
		}
		verify(authTokenRepository, never()).markUsed(any(), any());
	}

	@Test
	void verifyLosesTheRaceWhenAnotherRequestUsedTheTokenFirst() {
		UserEntity user = user(UserStatus.PENDING_VERIFICATION);
		AuthTokenEntity token = token(user.getId(), "raw", NOW.minusSeconds(60), NOW.plusSeconds(3600), null);
		when(authTokenRepository.findByTokenHashAndType(Sha256.hex("raw"), AuthTokenType.EMAIL_VERIFICATION)).thenReturn(Optional.of(token));
		when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
		when(authTokenRepository.markUsed(token.getId(), NOW)).thenReturn(0);

		assertRejected(() -> service.verifyEmail(new VerifyEmailRequest("raw")), HttpStatus.BAD_REQUEST, "TOKEN_INVALID_OR_EXPIRED");
		assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
	}

	// resend

	private void givenRecentTokens(UserEntity user, int count) {
		List<AuthTokenEntity> recent = new java.util.ArrayList<>();
		for (int i = 0; i < count; i++) {
			recent.add(token(user.getId(), "t" + i, NOW.minus(Duration.ofMinutes(50 - i * 10L)), NOW.plusSeconds(3600), null));
		}
		when(authTokenRepository.findByUserIdAndTypeAndCreatedAtAfterOrderByCreatedAtAsc(user.getId(), AuthTokenType.EMAIL_VERIFICATION,
				NOW.minus(Duration.ofHours(1)))).thenReturn(recent);
	}

	@Test
	void resendDoesNothingForAnUnknownEmailAndSaysNothing() {
		when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

		service.resendVerification(new ResendVerificationRequest(" Nobody@Example.com "));

		verifyNoInteractions(authTokenRepository, notificationService);
	}

	@Test
	void resendDoesNothingForAnAccountThatIsNotWaitingForVerification() {
		UserEntity active = user(UserStatus.ACTIVE);
		when(userRepository.findByEmail("somchai@example.com")).thenReturn(Optional.of(active));

		service.resendVerification(new ResendVerificationRequest("somchai@example.com"));

		verifyNoInteractions(authTokenRepository, notificationService);
	}

	@Test
	void resendQueuesAnotherEmailWhileUnderTheLimit() {
		UserEntity user = user(UserStatus.PENDING_VERIFICATION);
		when(userRepository.findByEmail("somchai@example.com")).thenReturn(Optional.of(user));
		givenRecentTokens(user, 3);

		service.resendVerification(new ResendVerificationRequest("Somchai@example.com"));

		verify(authTokenRepository).save(any(AuthTokenEntity.class));
		verify(notificationService).queueEmail(eq(user.getId()), eq(NotificationType.EMAIL_VERIFICATION), eq("somchai@example.com"),
				anyString(), anyString());
	}

	@Test
	void resendAllowsThreeResendsAfterTheSignUpEmailAndRejectsTheFourth() {
		UserEntity user = user(UserStatus.PENDING_VERIFICATION);
		when(userRepository.findByEmail("somchai@example.com")).thenReturn(Optional.of(user));
		givenRecentTokens(user, 4);

		assertThatThrownBy(() -> service.resendVerification(new ResendVerificationRequest("somchai@example.com")))
				.isInstanceOfSatisfying(BusinessException.class, ex -> {
					assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
					assertThat(ex.getCode()).isEqualTo("RATE_LIMITED");
					// the oldest token was created 50 minutes ago, so it leaves the one-hour window in 10 minutes
					assertThat(ex.getRetryAfterSecond()).isEqualTo(600L);
				});
		verify(authTokenRepository, never()).save(any());
		verifyNoInteractions(notificationService);
	}

	@Test
	void resendWaitsUntilEnoughOldTokensLeaveTheWindowWhenThereAreMoreThanFour() {
		UserEntity user = user(UserStatus.PENDING_VERIFICATION);
		when(userRepository.findByEmail("somchai@example.com")).thenReturn(Optional.of(user));
		givenRecentTokens(user, 5);

		assertThatThrownBy(() -> service.resendVerification(new ResendVerificationRequest("somchai@example.com")))
				.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getRetryAfterSecond()).isEqualTo(1200L));
	}
}
