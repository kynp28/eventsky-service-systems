package com.eventsky.app.modules.auth.service;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.modules.auth.dto.LoginRequest;
import com.eventsky.app.modules.auth.dto.LogoutRequest;
import com.eventsky.app.modules.auth.dto.RefreshRequest;
import com.eventsky.app.modules.auth.dto.TokenResponse;
import com.eventsky.app.modules.user.constant.SystemRole;
import com.eventsky.app.modules.user.constant.UserStatus;
import com.eventsky.app.modules.user.entity.User;
import com.eventsky.app.modules.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SessionServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

	private final UserService userService = mock(UserService.class);
	private final RefreshTokenService refreshTokenService = mock(RefreshTokenService.class);
	private final JwtService jwtService = mock(JwtService.class);
	private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
	private SessionService service;
	private User user;

	@BeforeEach
	void setUp() {
		when(passwordEncoder.encode(anyString())).thenReturn("{bcrypt}dummy");
		when(passwordEncoder.matches("Passw0rd!", "{bcrypt}hash")).thenReturn(true);
		when(jwtService.createAccessToken(any(User.class), any(Instant.class))).thenReturn("access-token");
		when(jwtService.accessTokenTtlSecond()).thenReturn(900L);
		when(refreshTokenService.startSession(any(UUID.class), any(Instant.class))).thenReturn("refresh-token");
		service = new SessionService(userService, refreshTokenService, jwtService, passwordEncoder, Clock.fixed(NOW, ZoneOffset.UTC));
		user = userWith(UserStatus.ACTIVE);
		when(userService.findByEmail("somchai@example.com")).thenReturn(Optional.of(user));
	}

	private static User userWith(UserStatus status) {
		User user = User.register("somchai@example.com", "{bcrypt}hash", "Somchai Jaidee", null, false, NOW);
		ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(user, "status", status);
		return user;
	}

	private static LoginRequest login(String password) {
		return new LoginRequest("somchai@example.com", password);
	}

	private void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, HttpStatus status, String code) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, ex -> {
			assertThat(ex.getStatus()).isEqualTo(status);
			assertThat(ex.getCode()).isEqualTo(code);
		});
	}

	// login

	@Test
	void loginReturnsBothTokensAndTheUserSummary() {
		TokenResponse response = service.login(login("Passw0rd!"));

		assertThat(response.accessToken()).isEqualTo("access-token");
		assertThat(response.refreshToken()).isEqualTo("refresh-token");
		assertThat(response.tokenType()).isEqualTo("Bearer");
		assertThat(response.expiresIn()).isEqualTo(900L);
		assertThat(response.user().id()).isEqualTo(user.getId());
		assertThat(response.user().fullName()).isEqualTo("Somchai Jaidee");
		assertThat(response.user().systemRole()).isEqualTo(SystemRole.USER);
		verify(refreshTokenService).startSession(user.getId(), NOW);
	}

	@Test
	void loginRecordsTheTimeAndClearsEarlierFailures() {
		for (int i = 0; i < 3; i++) {
			user.recordFailedLogin(NOW, 5, Duration.ofMinutes(15));
		}

		service.login(login("Passw0rd!"));

		assertThat(user.getFailedLoginCount()).isZero();
		assertThat(user.getLastLoginAt()).isEqualTo(NOW);
	}

	@Test
	void loginGivesTheSameAnswerForAnUnknownEmailAndStillChecksAPasswordHash() {
		when(userService.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

		assertRejected(() -> service.login(new LoginRequest("nobody@example.com", "Passw0rd!")), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
		verify(passwordEncoder).matches("not-a-real-password", "{bcrypt}dummy");
		verifyNoInteractions(refreshTokenService);
	}

	@Test
	void loginRejectsAWrongPasswordAndCountsIt() {
		assertRejected(() -> service.login(login("wrong")), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");

		assertThat(user.getFailedLoginCount()).isEqualTo((short) 1);
		verifyNoInteractions(refreshTokenService);
	}

	@Test
	void theFifthWrongPasswordInARowLocksTheAccountForFifteenMinutes() {
		for (int i = 0; i < 5; i++) {
			assertRejected(() -> service.login(login("wrong")), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
		}

		assertThat(user.getLockedUntil()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
	}

	@Test
	void aLockedAccountIsRefusedEvenWithTheRightPassword() {
		ReflectionTestUtils.setField(user, "lockedUntil", NOW.plus(Duration.ofMinutes(10)));

		assertRejected(() -> service.login(login("Passw0rd!")), HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED");

		verify(passwordEncoder, never()).matches("Passw0rd!", "{bcrypt}hash");
		verifyNoInteractions(refreshTokenService);
	}

	@Test
	void aLockThatHasEndedLetsTheUserInAgain() {
		ReflectionTestUtils.setField(user, "lockedUntil", NOW.minusSeconds(1));

		service.login(login("Passw0rd!"));

		assertThat(user.getLockedUntil()).isNull();
	}

	@Test
	void anUnverifiedAccountIsToldToVerifyOnlyAfterTheRightPassword() {
		user = userWith(UserStatus.PENDING_VERIFICATION);
		when(userService.findByEmail("somchai@example.com")).thenReturn(Optional.of(user));

		assertRejected(() -> service.login(login("wrong")), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
		assertRejected(() -> service.login(login("Passw0rd!")), HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED");
		verifyNoInteractions(refreshTokenService);
	}

	@Test
	void aSuspendedOrDeactivatedAccountIsRefused() {
		for (UserStatus status : new UserStatus[] {UserStatus.SUSPENDED, UserStatus.DEACTIVATED}) {
			user = userWith(status);
			when(userService.findByEmail("somchai@example.com")).thenReturn(Optional.of(user));

			assertRejected(() -> service.login(login("Passw0rd!")), HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED");
		}
		verifyNoInteractions(refreshTokenService);
	}

	@Test
	void aPasswordLongerThan72BytesIsRefusedWithoutReachingTheHashFunction() {
		String tooLong = "a1".repeat(40);

		assertRejected(() -> service.login(login(tooLong)), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");

		verify(passwordEncoder, never()).matches(tooLong, "{bcrypt}hash");
		assertThat(user.getFailedLoginCount()).isEqualTo((short) 1);
	}

	@Test
	void anAccountWithoutAPasswordCannotLogIn() {
		ReflectionTestUtils.setField(user, "passwordHash", null);

		assertRejected(() -> service.login(login("Passw0rd!")), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
	}

	// refresh

	@Test
	void refreshReturnsANewPairForTheUserOfTheRotatedToken() {
		when(refreshTokenService.rotate("old-refresh", NOW))
				.thenReturn(new RefreshTokenService.Issued(user.getId(), UUID.randomUUID(), "new-refresh"));
		when(userService.findById(user.getId())).thenReturn(Optional.of(user));

		TokenResponse response = service.refresh(new RefreshRequest("old-refresh"));

		assertThat(response.accessToken()).isEqualTo("access-token");
		assertThat(response.refreshToken()).isEqualTo("new-refresh");
		assertThat(response.user().id()).isEqualTo(user.getId());
	}

	@Test
	void refreshPassesTheReuseErrorThroughAndIssuesNothing() {
		when(refreshTokenService.rotate("used", NOW))
				.thenThrow(new BusinessException(HttpStatus.UNAUTHORIZED, "reused", "REFRESH_TOKEN_REUSED"));

		assertRejected(() -> service.refresh(new RefreshRequest("used")), HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_REUSED");
		verifyNoInteractions(jwtService, userService);
	}

	@Test
	void refreshEndsTheSessionWhenTheAccountWasSuspendedMeanwhile() {
		user = userWith(UserStatus.SUSPENDED);
		UUID familyId = UUID.randomUUID();
		when(refreshTokenService.rotate("old-refresh", NOW)).thenReturn(new RefreshTokenService.Issued(user.getId(), familyId, "new-refresh"));
		when(userService.findById(user.getId())).thenReturn(Optional.of(user));

		assertRejected(() -> service.refresh(new RefreshRequest("old-refresh")), HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED");

		verify(refreshTokenService).endFamily(familyId, NOW);
		verifyNoInteractions(jwtService);
	}

	@Test
	void refreshRejectsATokenWhoseUserNoLongerExists() {
		when(refreshTokenService.rotate("old-refresh", NOW))
				.thenReturn(new RefreshTokenService.Issued(UUID.randomUUID(), UUID.randomUUID(), "new-refresh"));
		when(userService.findById(any(UUID.class))).thenReturn(Optional.empty());

		assertRejected(() -> service.refresh(new RefreshRequest("old-refresh")), HttpStatus.UNAUTHORIZED, "TOKEN_INVALID_OR_EXPIRED");
	}

	// logout

	@Test
	void logoutEndsTheSessionOfTheSignedInUser() {
		service.logout(user.getId(), new LogoutRequest("my-refresh"));

		verify(refreshTokenService, times(1)).endSession("my-refresh", user.getId(), NOW);
	}
}
