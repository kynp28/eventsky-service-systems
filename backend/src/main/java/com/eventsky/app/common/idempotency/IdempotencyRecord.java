package com.eventsky.app.common.idempotency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "idempotency_record")
public class IdempotencyRecord {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "scope_user", nullable = false)
	private String scopeUser;

	@Column(name = "http_method", nullable = false)
	private String httpMethod;

	@Column(name = "request_path", nullable = false)
	private String requestPath;

	@Column(name = "idempotency_key", nullable = false)
	private String idempotencyKey;

	@Column(name = "request_hash", nullable = false)
	private String requestHash;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false)
	private IdempotencyStatus status;

	@Column(name = "response_status")
	private Integer responseStatus;

	@Column(name = "response_content_type")
	private String responseContentType;

	@Column(name = "response_body")
	private String responseBody;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	protected IdempotencyRecord() {
	}

	public static IdempotencyRecord inProgress(IdempotencyKeyRef ref, String requestHash, Instant now, Instant expiresAt) {
		IdempotencyRecord record = new IdempotencyRecord();
		record.scopeUser = ref.scopeUser();
		record.httpMethod = ref.httpMethod();
		record.requestPath = ref.requestPath();
		record.idempotencyKey = ref.key();
		record.requestHash = requestHash;
		record.status = IdempotencyStatus.IN_PROGRESS;
		record.createdAt = now;
		record.expiresAt = expiresAt;
		return record;
	}

	public void complete(int responseStatus, String responseContentType, String responseBody, Instant expiresAt) {
		this.status = IdempotencyStatus.COMPLETED;
		this.responseStatus = responseStatus;
		this.responseContentType = responseContentType;
		this.responseBody = responseBody;
		this.expiresAt = expiresAt;
	}

	public UUID getId() {
		return id;
	}

	public String getScopeUser() {
		return scopeUser;
	}

	public String getHttpMethod() {
		return httpMethod;
	}

	public String getRequestPath() {
		return requestPath;
	}

	public String getIdempotencyKey() {
		return idempotencyKey;
	}

	public String getRequestHash() {
		return requestHash;
	}

	public IdempotencyStatus getStatus() {
		return status;
	}

	public Integer getResponseStatus() {
		return responseStatus;
	}

	public String getResponseContentType() {
		return responseContentType;
	}

	public String getResponseBody() {
		return responseBody;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getExpiresAt() {
		return expiresAt;
	}
}
