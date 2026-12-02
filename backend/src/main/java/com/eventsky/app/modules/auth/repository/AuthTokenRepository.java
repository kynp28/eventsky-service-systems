package com.eventsky.app.modules.auth.repository;

import com.eventsky.app.modules.auth.constants.AuthTokenType;
import com.eventsky.app.modules.auth.entity.AuthTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuthTokenRepository extends JpaRepository<AuthTokenEntity, UUID> {

	Optional<AuthTokenEntity> findByTokenHashAndType(String tokenHash, AuthTokenType type);

	List<AuthTokenEntity> findByUserIdAndTypeAndCreatedAtAfterOrderByCreatedAtAsc(UUID userId, AuthTokenType type, Instant since);

	/**
	 * Marks the token used only if nobody did first, so two requests with the same link cannot both succeed. Returns 1 for the winner.
	 */
	@Modifying
	@Query("update AuthTokenEntity t set t.usedAt = :now where t.id = :id and t.usedAt is null")
	int markUsed(@Param("id") UUID id, @Param("now") Instant now);
}
