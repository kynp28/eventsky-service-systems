package com.eventsky.app.modules.auth.service;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.common.security.Sha256;
import com.eventsky.app.modules.auth.config.JwtProperty;
import com.eventsky.app.modules.auth.entity.RefreshToken;
import com.eventsky.app.modules.auth.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import static com.eventsky.app.common.constant.ErrorCodeConstant.REFRESH_TOKEN_REUSED;
import static com.eventsky.app.common.constant.ErrorCodeConstant.TOKEN_INVALID_OR_EXPIRED;

/**
 * Refresh tokens: start a session, rotate a token for a new one, end a session. Each token works once; showing a token that was
 * already used ends the whole session, because only a thief or a stale copy would do that.
 * The methods that can throw keep their changes (noRollbackFor), otherwise ending the session would be rolled back with the error.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

	private static final int TOKEN_BYTE = 32;

	/** The new raw token with the user and the session (family) it belongs to. */
	public record Issued(UUID userId, UUID familyId, String rawToken) {
	}

	private final RefreshTokenRepository refreshTokenRepository;
	private final JwtProperty jwtProperty;
	private final SecureRandom secureRandom = new SecureRandom();

	/** Starts a new session (a new family) for the user and returns the raw token, which exists only here and in the response. */
	@Transactional
	public String startSession(UUID userId, Instant now) {
		return save(userId, UUID.randomUUID(), now);
	}

	/**
	 * Spends the token and returns a new one of the same session.
	 *
	 * @throws BusinessException 401 TOKEN_INVALID_OR_EXPIRED unknown or expired token, 401 REFRESH_TOKEN_REUSED the token was already used
	 */
	@Transactional(noRollbackFor = BusinessException.class)
	public Issued rotate(String rawToken, Instant now) {
		RefreshToken token = refreshTokenRepository.findByTokenHash(Sha256.hex(rawToken.trim())).orElseThrow(RefreshTokenService::invalid);
		if (token.isRevoked()) {
			throw reused(token, now);
		}
		if (token.isExpired(now)) {
			throw invalid();
		}
		if (refreshTokenRepository.revoke(token.getId(), now) != 1) {
			// Another request used this token a moment ago, so this one is a second use of it.
			throw reused(token, now);
		}
		return new Issued(token.getUserId(), token.getFamilyId(), save(token.getUserId(), token.getFamilyId(), now));
	}

	/** Ends the session of this token when it belongs to the user; an unknown or foreign token changes nothing. */
	@Transactional
	public void endSession(String rawToken, UUID userId, Instant now) {
		Optional<RefreshToken> token = refreshTokenRepository.findByTokenHash(Sha256.hex(rawToken.trim()));
		if (token.isPresent() && token.get().getUserId().equals(userId)) {
			refreshTokenRepository.revokeFamily(token.get().getFamilyId(), now);
		}
	}

	/** Ends every session of the family; used when the account can no longer sign in. */
	@Transactional
	public void endFamily(UUID familyId, Instant now) {
		refreshTokenRepository.revokeFamily(familyId, now);
	}

	private String save(UUID userId, UUID familyId, Instant now) {
		byte[] randomByte = new byte[TOKEN_BYTE];
		secureRandom.nextBytes(randomByte);
		String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(randomByte);
		refreshTokenRepository.save(RefreshToken.issue(userId, familyId, Sha256.hex(raw), now.plus(jwtProperty.refreshTokenTtl())));
		return raw;
	}

	private BusinessException reused(RefreshToken token, Instant now) {
		refreshTokenRepository.revokeFamily(token.getFamilyId(), now);
		return new BusinessException(HttpStatus.UNAUTHORIZED, "This refresh token was already used; sign in again", REFRESH_TOKEN_REUSED);
	}

	private static BusinessException invalid() {
		return new BusinessException(HttpStatus.UNAUTHORIZED, "The refresh token is invalid or has expired", TOKEN_INVALID_OR_EXPIRED);
	}
}
