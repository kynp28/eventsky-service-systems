package com.eventsky.app.modules.user.service;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.modules.user.constant.UserStatus;
import com.eventsky.app.modules.user.entity.User;
import com.eventsky.app.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static com.eventsky.app.common.constant.ErrorCodeConstant.EMAIL_ALREADY_EXISTS;

/**
 * Finds and creates users. Emails are stored in lower case, so every lookup goes through the same normalization.
 */
@Service
@RequiredArgsConstructor
public class UserService {

	private final UserRepository userRepository;

	/**
	 * @throws BusinessException 409 the email already has an account
	 */
	@Transactional
	public User createPendingUser(String email, String passwordHash, String fullName, String phone, boolean marketingOptIn,
			Instant pdpaConsentedAt) {
		String normalizedEmail = normalizeEmail(email);
		if (userRepository.existsByEmail(normalizedEmail)) {
			throw emailAlreadyExists();
		}
		User user = User.register(normalizedEmail, passwordHash, fullName, phone, marketingOptIn, pdpaConsentedAt);
		try {
			return userRepository.saveAndFlush(user);
		} catch (DataIntegrityViolationException ex) {
			// Two sign-ups with the same email at the same moment: the unique index lets only one through.
			throw emailAlreadyExists();
		}
	}

	/** The user with this email, only while the account is still waiting for email verification. */
	@Transactional(readOnly = true)
	public Optional<User> findPendingByEmail(String email) {
		return userRepository.findByEmail(normalizeEmail(email)).filter(user -> user.getStatus() == UserStatus.PENDING_VERIFICATION);
	}

	/** The user with this email in any status; the email is matched in lower case. */
	@Transactional(readOnly = true)
	public Optional<User> findByEmail(String email) {
		return userRepository.findByEmail(normalizeEmail(email));
	}

	/** The user with this id in any status. */
	@Transactional(readOnly = true)
	public Optional<User> findById(UUID id) {
		return userRepository.findById(id);
	}

	/** The user with this id, only while the account is still waiting for email verification. */
	@Transactional(readOnly = true)
	public Optional<User> findPendingById(UUID id) {
		return userRepository.findById(id).filter(user -> user.getStatus() == UserStatus.PENDING_VERIFICATION);
	}

	public static String normalizeEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

	private static BusinessException emailAlreadyExists() {
		return new BusinessException(HttpStatus.CONFLICT, "This email is already registered", EMAIL_ALREADY_EXISTS);
	}
}
