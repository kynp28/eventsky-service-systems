package com.eventsky.app.common.idempotency;

/**
 * A key is unique per user, method and path, so the same key on another endpoint or by another user is a different request.
 */
public record IdempotencyKeyRef(String scopeUser, String httpMethod, String requestPath, String key) {
}
