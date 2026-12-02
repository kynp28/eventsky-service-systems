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
import com.eventsky.app.modules.user.entity.UserEntity;
import com.eventsky.app.modules.user.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import static com.eventsky.app.common.constants.ErrorCodeConstant.VALIDATION_ERROR;

/**
 * Sign-up and email verification. It only puts the pieces in order: UserService owns users, VerificationTokenService owns tokens,
 * NotificationService queues the email. A separate job sends it.
 */
@Service
public class AuthService {

	static final int PASSWORD_MAX_BYTE = 72;
	private static final String VERIFICATION_SUBJECT = "Verify your Eventsky email";

	private final UserService userService;
	private final VerificationTokenService verificationTokenService;
	private final NotificationService notificationService;
	private final PasswordEncoder passwordEncoder;
	private final AuthProperty authProperty;
	private final Clock clock;

	@Autowired
	public AuthService(UserService userService, VerificationTokenService verificationTokenService,
			NotificationService notificationService, PasswordEncoder passwordEncoder, AuthProperty authProperty) {
		this(userService, verificationTokenService, notificationService, passwordEncoder, authProperty, Clock.systemUTC());
	}

	AuthService(UserService userService, VerificationTokenService verificationTokenService, NotificationService notificationService,
			PasswordEncoder passwordEncoder, AuthProperty authProperty, Clock clock) {
		this.userService = userService;
		this.verificationTokenService = verificationTokenService;
		this.notificationService = notificationService;
		this.passwordEncoder = passwordEncoder;
		this.authProperty = authProperty;
		this.clock = clock;
	}

	/**
	 * @throws BusinessException 400 password longer than 72 bytes, 409 the email already has an account
	 */
	@Transactional
	public RegisterResponse register(RegisterRequest request) {
		if (request.password().getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTE) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "password: must be at most " + PASSWORD_MAX_BYTE + " bytes", VALIDATION_ERROR);
		}
		Instant now = clock.instant();
		UserEntity user = userService.createPendingUser(request.email(), passwordEncoder.encode(request.password()),
				request.fullName().trim(), blankToNull(request.phone()), Boolean.TRUE.equals(request.marketingOptIn()), now);
		queueVerificationEmail(user, now);
		return RegisterResponse.from(user);
	}

	/**
	 * @throws BusinessException 400 the token is unknown, expired, already used, or its account is no longer waiting for verification
	 */
	@Transactional
	public VerifyEmailResponse verifyEmail(VerifyEmailRequest request) {
		Instant now = clock.instant();
		UserEntity user = userService.findPendingById(verificationTokenService.consume(request.token(), now))
				.orElseThrow(VerificationTokenService::invalidToken);
		user.verifyEmail(now);
		return VerifyEmailResponse.from(user);
	}

	/**
	 * Answers the same whether or not the email has an account, so the endpoint cannot be used to find out who is registered.
	 *
	 * @throws BusinessException 429 too many verification emails in the last hour
	 */
	@Transactional
	public void resendVerification(ResendVerificationRequest request) {
		Optional<UserEntity> found = userService.findPendingByEmail(request.email());
		if (found.isEmpty()) {
			return;
		}
		Instant now = clock.instant();
		verificationTokenService.ensureResendAllowed(found.get().getId(), now);
		queueVerificationEmail(found.get(), now);
	}

	private void queueVerificationEmail(UserEntity user, Instant now) {
		String token = verificationTokenService.issue(user.getId(), now);
		String body = "Open this link to verify your email: " + authProperty.verificationUrl() + token
				+ "\nThe link expires in " + authProperty.verificationTtl().toHours() + " hours.";
		notificationService.queueEmail(user.getId(), NotificationType.EMAIL_VERIFICATION, user.getEmail(), VERIFICATION_SUBJECT, body);
	}

	private static String blankToNull(String text) {
		return text == null || text.isBlank() ? null : text.trim();
	}
}
