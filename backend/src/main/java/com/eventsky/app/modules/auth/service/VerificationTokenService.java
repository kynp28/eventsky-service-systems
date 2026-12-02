package com.eventsky.app.modules.auth.service;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.common.security.Sha256;
import com.eventsky.app.modules.auth.config.AuthProperty;
import com.eventsky.app.modules.auth.constants.AuthTokenType;
import com.eventsky.app.modules.auth.entity.AuthTokenEntity;
import com.eventsky.app.modules.auth.repository.AuthTokenRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static com.eventsky.app.common.constants.ErrorCodeConstant.TOKEN_INVALID_OR_EXPIRED;

/**
 * Email verification tokens: issue one, spend one, and count how many were sent in the last hour. Only the SHA-256 of a token is stored.
 */
@Service
public class VerificationTokenService {

	static final int RESEND_LIMIT = 3;
	static final Duration RESEND_WINDOW = Duration.ofHours(1);
	private static final int TOKEN_BYTE = 32;

	private final AuthTokenRepository authTokenRepository;
	private final AuthProperty authProperty;
	private final SecureRandom secureRandom = new SecureRandom();

	public VerificationTokenService(AuthTokenRepository authTokenRepository, AuthProperty authProperty) {
		this.authTokenRepository = authTokenRepository;
		this.authProperty = authProperty;
	}

	/** Saves a new token for the user and returns the raw value, which exists only here and in the email. */
	@Transactional
	public String issue(UUID userId, Instant now) {
		byte[] randomByte = new byte[TOKEN_BYTE];
		secureRandom.nextBytes(randomByte);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(randomByte);
		authTokenRepository.save(AuthTokenEntity.issue(userId, AuthTokenType.EMAIL_VERIFICATION, Sha256.hex(token),
				now.plus(authProperty.verificationTtl())));
		return token;
	}

	/**
	 * Spends the token and returns the user it belongs to. Marking it used is a single update that only one request can win,
	 * so two requests with the same link cannot both succeed.
	 *
	 * @throws BusinessException 400 the token is unknown, expired or already used
	 */
	@Transactional
	public UUID consume(String rawToken, Instant now) {
		AuthTokenEntity token = authTokenRepository.findByTokenHashAndType(Sha256.hex(rawToken.trim()), AuthTokenType.EMAIL_VERIFICATION)
				.filter(found -> found.isUsable(now))
				.orElseThrow(VerificationTokenService::invalidToken);
		if (authTokenRepository.markUsed(token.getId(), now) != 1) {
			throw invalidToken();
		}
		return token.getUserId();
	}

	/**
	 * The sign-up email counts toward the window, so one sign-up email plus RESEND_LIMIT resends fit in an hour.
	 *
	 * @throws BusinessException 429 too many verification emails in the last hour, with the seconds to wait
	 */
	@Transactional(readOnly = true)
	public void ensureResendAllowed(UUID userId, Instant now) {
		List<AuthTokenEntity> recentList = authTokenRepository.findByUserIdAndTypeAndCreatedAtAfterOrderByCreatedAtAsc(
				userId, AuthTokenType.EMAIL_VERIFICATION, now.minus(RESEND_WINDOW));
		if (recentList.size() > RESEND_LIMIT) {
			Instant freeAt = recentList.get(recentList.size() - RESEND_LIMIT - 1).getCreatedAt().plus(RESEND_WINDOW);
			long waitSecond = Math.max(Duration.between(now, freeAt).getSeconds(), 1);
			throw BusinessException.tooManyRequests("Too many verification emails, retry after " + waitSecond + " seconds", waitSecond);
		}
	}

	public static BusinessException invalidToken() {
		return new BusinessException(HttpStatus.BAD_REQUEST, "The verification link is invalid or has expired", TOKEN_INVALID_OR_EXPIRED);
	}
}
