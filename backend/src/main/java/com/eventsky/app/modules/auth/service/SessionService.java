package com.eventsky.app.modules.auth.service;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.modules.auth.dto.LoginRequest;
import com.eventsky.app.modules.auth.dto.LogoutRequest;
import com.eventsky.app.modules.auth.dto.RefreshRequest;
import com.eventsky.app.modules.auth.dto.TokenResponse;
import com.eventsky.app.modules.auth.dto.UserSummary;
import com.eventsky.app.modules.user.constant.UserStatus;
import com.eventsky.app.modules.user.entity.User;
import com.eventsky.app.modules.user.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static com.eventsky.app.common.constant.ErrorCodeConstant.ACCOUNT_LOCKED;
import static com.eventsky.app.common.constant.ErrorCodeConstant.ACCOUNT_SUSPENDED;
import static com.eventsky.app.common.constant.ErrorCodeConstant.EMAIL_NOT_VERIFIED;
import static com.eventsky.app.common.constant.ErrorCodeConstant.INVALID_CREDENTIALS;
import static com.eventsky.app.common.constant.ErrorCodeConstant.TOKEN_INVALID_OR_EXPIRED;

/**
 * Login, refresh and logout. Login and refresh keep their changes when they end with an error (noRollbackFor): the failed-password
 * count, the lock and the ended session must not be rolled back together with the error that reports them.
 */
@Service
public class SessionService {

	static final int LOGIN_MAX_FAILURE = 5;
	static final Duration LOCK_DURATION = Duration.ofMinutes(15);
	private static final String DUMMY_PASSWORD = "not-a-real-password";

	private final UserService userService;
	private final RefreshTokenService refreshTokenService;
	private final JwtService jwtService;
	private final PasswordEncoder passwordEncoder;
	private final Clock clock;
	/** Checked against when the email is unknown, so an unknown email takes as long as a wrong password. */
	private final String dummyHash;

	@Autowired
	public SessionService(UserService userService, RefreshTokenService refreshTokenService, JwtService jwtService,
			PasswordEncoder passwordEncoder) {
		this(userService, refreshTokenService, jwtService, passwordEncoder, Clock.systemUTC());
	}

	SessionService(UserService userService, RefreshTokenService refreshTokenService, JwtService jwtService,
			PasswordEncoder passwordEncoder, Clock clock) {
		this.userService = userService;
		this.refreshTokenService = refreshTokenService;
		this.jwtService = jwtService;
		this.passwordEncoder = passwordEncoder;
		this.clock = clock;
		this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
	}

	/**
	 * A wrong email and a wrong password give the same answer. The account status is revealed only after the password is right.
	 *
	 * @throws BusinessException 401 INVALID_CREDENTIALS, 403 ACCOUNT_LOCKED, 403 EMAIL_NOT_VERIFIED, 403 ACCOUNT_SUSPENDED
	 */
	@Transactional(noRollbackFor = BusinessException.class)
	public TokenResponse login(LoginRequest request) {
		Instant now = clock.instant();
		Optional<User> found = userService.findByEmail(request.email());
		if (found.isEmpty()) {
			passwordEncoder.matches(DUMMY_PASSWORD, dummyHash);
			throw invalidCredentials();
		}
		User user = found.get();
		if (user.isLocked(now)) {
			throw locked(user, now);
		}
		if (!passwordMatches(request.password(), user)) {
			user.recordFailedLogin(now, LOGIN_MAX_FAILURE, LOCK_DURATION);
			throw invalidCredentials();
		}
		checkStatus(user);
		user.recordSuccessfulLogin(now);
		return tokensFor(user, refreshTokenService.startSession(user.getId(), now), now);
	}

	/**
	 * @throws BusinessException 401 TOKEN_INVALID_OR_EXPIRED, 401 REFRESH_TOKEN_REUSED, 403 when the account can no longer sign in
	 */
	@Transactional(noRollbackFor = BusinessException.class)
	public TokenResponse refresh(RefreshRequest request) {
		Instant now = clock.instant();
		RefreshTokenService.Issued issued = refreshTokenService.rotate(request.refreshToken(), now);
		User user = userService.findById(issued.userId()).orElseThrow(SessionService::invalidToken);
		if (user.getStatus() != UserStatus.ACTIVE) {
			refreshTokenService.endFamily(issued.familyId(), now);
			checkStatus(user);
		}
		return tokensFor(user, issued.rawToken(), now);
	}

	/** Ends the session of the refresh token. The access token stays valid until it expires because it is not stored. */
	@Transactional
	public void logout(UUID userId, LogoutRequest request) {
		refreshTokenService.endSession(request.refreshToken(), userId, clock.instant());
	}

	private boolean passwordMatches(String password, User user) {
		boolean tooLong = password.getBytes(StandardCharsets.UTF_8).length > AuthService.PASSWORD_MAX_BYTE;
		if (user.getPasswordHash() == null || tooLong) {
			// No account has such a password, and the hash function may refuse it; spend the same time on a fixed one instead.
			passwordEncoder.matches(DUMMY_PASSWORD, dummyHash);
			return false;
		}
		return passwordEncoder.matches(password, user.getPasswordHash());
	}

	private void checkStatus(User user) {
		if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
			throw new BusinessException(HttpStatus.FORBIDDEN, "Verify your email before signing in", EMAIL_NOT_VERIFIED);
		}
		if (user.getStatus() != UserStatus.ACTIVE) {
			throw new BusinessException(HttpStatus.FORBIDDEN, "This account is suspended", ACCOUNT_SUSPENDED);
		}
	}

	private TokenResponse tokensFor(User user, String refreshToken, Instant now) {
		return TokenResponse.of(jwtService.createAccessToken(user, now), refreshToken, jwtService.accessTokenTtlSecond(), UserSummary.from(user));
	}

	private static BusinessException locked(User user, Instant now) {
		long minute = Math.max(1, (Duration.between(now, user.getLockedUntil()).getSeconds() + 59) / 60);
		return new BusinessException(HttpStatus.FORBIDDEN, "Too many failed sign-ins; try again in " + minute + " minutes", ACCOUNT_LOCKED);
	}

	private static BusinessException invalidCredentials() {
		return new BusinessException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect", INVALID_CREDENTIALS);
	}

	private static BusinessException invalidToken() {
		return new BusinessException(HttpStatus.UNAUTHORIZED, "The refresh token is invalid or has expired", TOKEN_INVALID_OR_EXPIRED);
	}
}
