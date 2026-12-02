package com.eventsky.app.modules.user.service;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.modules.user.constants.UserStatus;
import com.eventsky.app.modules.user.entity.UserEntity;
import com.eventsky.app.modules.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static com.eventsky.app.common.constants.ErrorCodeConstant.EMAIL_ALREADY_EXISTS;

/**
 * Finds and creates users. Emails are stored in lower case, so every lookup goes through the same normalization.
 */
@Service
public class UserService {

	private final UserRepository userRepository;

	public UserService(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	/**
	 * @throws BusinessException 409 the email already has an account
	 */
	@Transactional
	public UserEntity createPendingUser(String email, String passwordHash, String fullName, String phone, boolean marketingOptIn,
			Instant pdpaConsentedAt) {
		String normalizedEmail = normalizeEmail(email);
		if (userRepository.existsByEmail(normalizedEmail)) {
			throw emailAlreadyExists();
		}
		UserEntity user = UserEntity.register(normalizedEmail, passwordHash, fullName, phone, marketingOptIn, pdpaConsentedAt);
		try {
			return userRepository.saveAndFlush(user);
		} catch (DataIntegrityViolationException ex) {
			// Two sign-ups with the same email at the same moment: the unique index lets only one through.
			throw emailAlreadyExists();
		}
	}

	/** The user with this email, only while the account is still waiting for email verification. */
	@Transactional(readOnly = true)
	public Optional<UserEntity> findPendingByEmail(String email) {
		return userRepository.findByEmail(normalizeEmail(email)).filter(user -> user.getStatus() == UserStatus.PENDING_VERIFICATION);
	}

	/** The user with this id, only while the account is still waiting for email verification. */
	@Transactional(readOnly = true)
	public Optional<UserEntity> findPendingById(UUID id) {
		return userRepository.findById(id).filter(user -> user.getStatus() == UserStatus.PENDING_VERIFICATION);
	}

	public static String normalizeEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

	private static BusinessException emailAlreadyExists() {
		return new BusinessException(HttpStatus.CONFLICT, "This email is already registered", EMAIL_ALREADY_EXISTS);
	}
}
