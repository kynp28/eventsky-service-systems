package com.eventsky.app.common.idempotency;

import com.eventsky.app.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import static com.eventsky.app.common.constants.ErrorCodeConstant.IDEMPOTENCY_KEY_IN_PROGRESS;
import static com.eventsky.app.common.constants.ErrorCodeConstant.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY;
import static com.eventsky.app.common.constants.IdempotencyConstant.IN_PROGRESS_TTL;
import static com.eventsky.app.common.constants.IdempotencyConstant.RECORD_TTL;

@Service
public class IdempotencyService {

	private final IdempotencyRecordRepository repository;
	private final Clock clock;

	@Autowired
	public IdempotencyService(IdempotencyRecordRepository repository) {
		this(repository, Clock.systemUTC());
	}

	IdempotencyService(IdempotencyRecordRepository repository, Clock clock) {
		this.repository = repository;
		this.clock = clock;
	}

	/**
	 * Empty means the caller owns the key now and must run the handler. A present value is a finished request to replay.
	 * Each call commits on its own so a concurrent request with the same key sees the IN_PROGRESS row at once.
	 */
	@Transactional
	public Optional<IdempotencyRecord> begin(IdempotencyKeyRef ref, String requestHash) {
		Instant now = clock.instant();
		Optional<IdempotencyRecord> existing = find(ref);
		if (existing.isPresent()) {
			IdempotencyRecord record = existing.get();
			if (record.getExpiresAt().isAfter(now)) {
				if (!record.getRequestHash().equals(requestHash)) {
					throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY,
							"Idempotency-Key was already used with a different request body", IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY);
				}
				if (record.getStatus() == IdempotencyStatus.IN_PROGRESS) {
					throw inProgress();
				}
				return existing;
			}
			repository.delete(record);
			repository.flush();
		}
		try {
			repository.saveAndFlush(IdempotencyRecord.inProgress(ref, requestHash, now, now.plus(IN_PROGRESS_TTL)));
		} catch (DataIntegrityViolationException ex) {
			throw inProgress();
		}
		return Optional.empty();
	}

	@Transactional
	public void complete(IdempotencyKeyRef ref, int responseStatus, String responseContentType, String responseBody) {
		find(ref).ifPresent(record -> {
			record.complete(responseStatus, responseContentType, responseBody, clock.instant().plus(RECORD_TTL));
			repository.save(record);
		});
	}

	@Transactional
	public void release(IdempotencyKeyRef ref) {
		find(ref).ifPresent(repository::delete);
	}

	private Optional<IdempotencyRecord> find(IdempotencyKeyRef ref) {
		return repository.findByScopeUserAndHttpMethodAndRequestPathAndIdempotencyKey(ref.scopeUser(), ref.httpMethod(),
				ref.requestPath(), ref.key());
	}

	private static BusinessException inProgress() {
		return new BusinessException(HttpStatus.CONFLICT,
				"A request with this Idempotency-Key is still being processed", IDEMPOTENCY_KEY_IN_PROGRESS);
	}
}
