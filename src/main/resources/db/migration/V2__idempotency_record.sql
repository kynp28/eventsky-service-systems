-- Stores the outcome of requests that carry an Idempotency-Key so a retry gets the same response.
-- IN_PROGRESS rows guard a request that is still running; they expire early so a crash does not block the key for a day.
CREATE TABLE idempotency_record (
    id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    scope_user            varchar(150)  NOT NULL DEFAULT '',
    http_method           varchar(10)   NOT NULL,
    request_path          varchar(300)  NOT NULL,
    idempotency_key       varchar(80)   NOT NULL,
    request_hash          varchar(64)   NOT NULL,
    status                varchar(20)   NOT NULL,
    response_status       integer,
    response_content_type varchar(100),
    response_body         text,
    created_at            timestamptz   NOT NULL DEFAULT now(),
    expires_at            timestamptz   NOT NULL,
    CONSTRAINT chk_idempotency_record_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT uq_idempotency_record_scope UNIQUE (scope_user, http_method, request_path, idempotency_key)
);
CREATE INDEX idx_idempotency_record_expires_at ON idempotency_record (expires_at);
