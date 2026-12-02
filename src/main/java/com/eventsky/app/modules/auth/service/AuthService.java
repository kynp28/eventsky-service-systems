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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static com.eventsky.app.common.constants.ErrorCodeConstant.EMAIL_ALREADY_EXISTS;
import static com.eventsky.app.common.constants.ErrorCodeConstant.TOKEN_INVALID_OR_EXPIRED;
import static com.eventsky.app.common.constants.ErrorCodeConstant.VALIDATION_ERROR;

/**
 * Sign-up and email verification. The email is only queued here; a separate job sends it.
 */
@Service
public class AuthService {

	static final int RESEND_LIMIT = 3;
	static final Duration RESEND_WINDOW = Duration.ofHours(1);
	static final int PASSWORD_MAX_BYTE = 72;
	private static final int TOKEN_BYTE = 32;
	private static final String VERIFICATION_SUBJECT = "Verify your Eventsky email";

	private final UserRepository userRepository;
	private final AuthTokenRepository authTokenRepository;
	private final NotificationService notificationService;
	private final PasswordEncoder passwordEncoder;
	private final AuthProperty authProperty;
	private final Clock clock;
	private final SecureRandom secureRandom = new SecureRandom();

	@Autowired
	public AuthService(UserRepository userRepository, AuthTokenRepository authTokenRepository, NotificationService notificationService,
			PasswordEncoder passwordEncoder, AuthProperty authProperty) {
		this(userRepository, authTokenRepository, notificationService, passwordEncoder, authProperty, Clock.systemUTC());
	}

	AuthService(UserRepository userRepository, AuthTokenRepository authTokenRepository, NotificationService notificationService,
			PasswordEncoder passwordEncoder, AuthProperty authProperty, Clock clock) {
		this.userRepository = userRepository;
		this.authTokenRepository = authTokenRepository;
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
		String email = normalize(request.email());
		if (userRepository.existsByEmail(email)) {
			throw emailAlreadyExists();
		}
		Instant now = clock.instant();
		UserEntity user = UserEntity.register(email, passwordEncoder.encode(request.password()), request.fullName().trim(),
				blankToNull(request.phone()), Boolean.TRUE.equals(request.marketingOptIn()), now);
		try {
			userRepository.saveAndFlush(user);
		} catch (DataIntegrityViolationException ex) {
			// Two sign-ups with the same email at the same moment: the unique index lets only one through.
			throw emailAlreadyExists();
		}
		queueVerificationEmail(user, now);
		return new RegisterResponse(user.getId(), user.getStatus());
	}

	/**
	 * @throws BusinessException 400 the token is unknown, expired, already used, or its account is no longer waiting for verification
	 */
	@Transactional
	public VerifyEmailResponse verifyEmail(VerifyEmailRequest request) {
		Instant now = clock.instant();
		AuthTokenEntity token = authTokenRepository.findByTokenHashAndType(Sha256.hex(request.token().trim()), AuthTokenType.EMAIL_VERIFICATION)
				.filter(found -> found.isUsable(now))
				.orElseThrow(AuthService::invalidToken);
		UserEntity user = userRepository.findById(token.getUserId())
				.filter(found -> found.getStatus() == UserStatus.PENDING_VERIFICATION)
				.orElseThrow(AuthService::invalidToken);
		if (authTokenRepository.markUsed(token.getId(), now) != 1) {
			throw invalidToken();
		}
		user.verifyEmail(now);
		return new VerifyEmailResponse(user.getId(), user.getStatus());
	}

	/**
	 * Answers the same whether or not the email has an account, so the endpoint cannot be used to find out who is registered.
	 * The sign-up email counts toward the window, so one sign-up email plus RESEND_LIMIT resends fit in an hour.
	 *
	 * @throws BusinessException 429 too many verification emails in the last hour
	 */
	@Transactional
	public void resendVerification(ResendVerificationRequest request) {
		Optional<UserEntity> found = userRepository.findByEmail(normalize(request.email()))
				.filter(user -> user.getStatus() == UserStatus.PENDING_VERIFICATION);
		if (found.isEmpty()) {
			return;
		}
		UserEntity user = found.get();
		Instant now = clock.instant();
		List<AuthTokenEntity> recentList = authTokenRepository.findByUserIdAndTypeAndCreatedAtAfterOrderByCreatedAtAsc(
				user.getId(), AuthTokenType.EMAIL_VERIFICATION, now.minus(RESEND_WINDOW));
		if (recentList.size() > RESEND_LIMIT) {
			long waitSecond = Duration.between(now, recentList.get(recentList.size() - RESEND_LIMIT - 1).getCreatedAt().plus(RESEND_WINDOW)).getSeconds();
			throw BusinessException.tooManyRequests("Too many verification emails, retry after " + Math.max(waitSecond, 1) + " seconds",
					Math.max(waitSecond, 1));
		}
		queueVerificationEmail(user, now);
	}

	private void queueVerificationEmail(UserEntity user, Instant now) {
		byte[] randomByte = new byte[TOKEN_BYTE];
		secureRandom.nextBytes(randomByte);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(randomByte);
		authTokenRepository.save(AuthTokenEntity.issue(user.getId(), AuthTokenType.EMAIL_VERIFICATION, Sha256.hex(token),
				now.plus(authProperty.verificationTtl())));
		String body = "Open this link to verify your email: " + authProperty.verificationUrl() + token
				+ "\nThe link expires in " + authProperty.verificationTtl().toHours() + " hours.";
		notificationService.queueEmail(user.getId(), NotificationType.EMAIL_VERIFICATION, user.getEmail(), VERIFICATION_SUBJECT, body);
	}

	private static String normalize(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

	private static String blankToNull(String text) {
		return text == null || text.isBlank() ? null : text.trim();
	}

	private static BusinessException emailAlreadyExists() {
		return new BusinessException(HttpStatus.CONFLICT, "This email is already registered", EMAIL_ALREADY_EXISTS);
	}

	private static BusinessException invalidToken() {
		return new BusinessException(HttpStatus.BAD_REQUEST, "The verification link is invalid or has expired", TOKEN_INVALID_OR_EXPIRED);
	}
}
