package com.eventsky.app.modules.user.service;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.modules.user.constants.UserStatus;
import com.eventsky.app.modules.user.entity.UserEntity;
import com.eventsky.app.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

	private final UserRepository userRepository = mock(UserRepository.class);
	private final UserService service = new UserService(userRepository);

	private static UserEntity user(UserStatus status) {
		UserEntity user = UserEntity.register("somchai@example.com", "{bcrypt}hash", "Somchai", null, false, NOW);
		ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(user, "status", status);
		return user;
	}

	@Test
	void createStoresAPendingUserWithALowerCaseEmail() {
		when(userRepository.saveAndFlush(any(UserEntity.class))).thenAnswer(call -> call.getArgument(0));

		UserEntity created = service.createPendingUser("  Somchai@Example.COM ", "{bcrypt}hash", "Somchai Jaidee", "0812345678", true, NOW);

		ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
		verify(userRepository).existsByEmail("somchai@example.com");
		verify(userRepository).saveAndFlush(saved.capture());
		assertThat(created).isSameAs(saved.getValue());
		assertThat(created.getEmail()).isEqualTo("somchai@example.com");
		assertThat(created.getPasswordHash()).isEqualTo("{bcrypt}hash");
		assertThat(created.getFullName()).isEqualTo("Somchai Jaidee");
		assertThat(created.getPhone()).isEqualTo("0812345678");
		assertThat(created.isMarketingOptIn()).isTrue();
		assertThat(created.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
		assertThat(created.getPdpaConsentedAt()).isEqualTo(NOW);
	}

	@Test
	void createRejectsAnEmailThatAlreadyHasAnAccountWhateverItsCase() {
		when(userRepository.existsByEmail("somchai@example.com")).thenReturn(true);

		assertThatThrownBy(() -> service.createPendingUser("Somchai@example.com", "hash", "Somchai", null, false, NOW))
				.isInstanceOfSatisfying(BusinessException.class, ex -> {
					assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
					assertThat(ex.getCode()).isEqualTo("EMAIL_ALREADY_EXISTS");
				});
		verify(userRepository, never()).saveAndFlush(any());
	}

	@Test
	void createReportsTheSameConflictWhenTwoSignUpsRaceOnTheUniqueIndex() {
		when(userRepository.saveAndFlush(any(UserEntity.class))).thenThrow(new DataIntegrityViolationException("duplicate key"));

		assertThatThrownBy(() -> service.createPendingUser("somchai@example.com", "hash", "Somchai", null, false, NOW))
				.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getCode()).isEqualTo("EMAIL_ALREADY_EXISTS"));
	}

	@Test
	void findPendingByEmailLooksUpTheLowerCaseEmail() {
		UserEntity pending = user(UserStatus.PENDING_VERIFICATION);
		when(userRepository.findByEmail("somchai@example.com")).thenReturn(Optional.of(pending));

		assertThat(service.findPendingByEmail("  Somchai@Example.com ")).containsSame(pending);
	}

	@Test
	void findPendingByEmailIgnoresAccountsThatAreNotWaitingForVerification() {
		for (UserStatus status : new UserStatus[] {UserStatus.ACTIVE, UserStatus.SUSPENDED, UserStatus.DEACTIVATED}) {
			when(userRepository.findByEmail("somchai@example.com")).thenReturn(Optional.of(user(status)));

			assertThat(service.findPendingByEmail("somchai@example.com")).as(status.name()).isEmpty();
		}
	}

	@Test
	void findPendingByEmailIsEmptyForAnUnknownEmail() {
		when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

		assertThat(service.findPendingByEmail("nobody@example.com")).isEmpty();
	}

	@Test
	void findPendingByIdReturnsOnlyAPendingUser() {
		UserEntity pending = user(UserStatus.PENDING_VERIFICATION);
		UserEntity active = user(UserStatus.ACTIVE);
		when(userRepository.findById(pending.getId())).thenReturn(Optional.of(pending));
		when(userRepository.findById(active.getId())).thenReturn(Optional.of(active));
		UUID unknown = UUID.randomUUID();
		when(userRepository.findById(unknown)).thenReturn(Optional.empty());

		assertThat(service.findPendingById(pending.getId())).containsSame(pending);
		assertThat(service.findPendingById(active.getId())).isEmpty();
		assertThat(service.findPendingById(unknown)).isEmpty();
	}

	@Test
	void normalizeTrimsAndLowerCases() {
		assertThat(UserService.normalizeEmail("  A.B@Example.COM ")).isEqualTo("a.b@example.com");
	}
}
