package com.eventsky.app.common.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, UUID> {

	Optional<IdempotencyRecord> findByScopeUserAndHttpMethodAndRequestPathAndIdempotencyKey(String scopeUser,
			String httpMethod, String requestPath, String idempotencyKey);
}
