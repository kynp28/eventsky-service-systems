package com.eventsky.app.common.idempotency;

import org.springframework.dao.DataIntegrityViolationException;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Test double for the JPA repository that enforces the same unique key as the idempotency_record table.
 * It implements only the methods IdempotencyService calls and fails loudly on any other.
 */
final class InMemoryIdempotencyRecordRepository implements InvocationHandler {

	private final Map<String, IdempotencyRecord> storeMap = new LinkedHashMap<>();
	private final IdempotencyRecordRepository repository = (IdempotencyRecordRepository) Proxy.newProxyInstance(
			IdempotencyRecordRepository.class.getClassLoader(), new Class<?>[] {IdempotencyRecordRepository.class}, this);

	IdempotencyRecordRepository repository() {
		return repository;
	}

	List<IdempotencyRecord> recordList() {
		return List.copyOf(storeMap.values());
	}

	@Override
	public Object invoke(Object proxy, Method method, Object[] args) {
		switch (method.getName()) {
			case "findByScopeUserAndHttpMethodAndRequestPathAndIdempotencyKey":
				return Optional.ofNullable(storeMap.get(String.join("|", (String) args[0], (String) args[1], (String) args[2], (String) args[3])));
			case "saveAndFlush":
				IdempotencyRecord inserted = (IdempotencyRecord) args[0];
				if (storeMap.containsKey(keyOf(inserted))) {
					throw new DataIntegrityViolationException("duplicate " + keyOf(inserted));
				}
				storeMap.put(keyOf(inserted), inserted);
				return inserted;
			case "save":
				IdempotencyRecord saved = (IdempotencyRecord) args[0];
				storeMap.put(keyOf(saved), saved);
				return saved;
			case "delete":
				storeMap.remove(keyOf((IdempotencyRecord) args[0]));
				return null;
			case "flush":
				return null;
			case "toString":
				return "InMemoryIdempotencyRecordRepository";
			case "hashCode":
				return System.identityHashCode(proxy);
			case "equals":
				return proxy == args[0];
			default:
				throw new UnsupportedOperationException(method.getName());
		}
	}

	private static String keyOf(IdempotencyRecord record) {
		return String.join("|", record.getScopeUser(), record.getHttpMethod(), record.getRequestPath(), record.getIdempotencyKey());
	}
}
