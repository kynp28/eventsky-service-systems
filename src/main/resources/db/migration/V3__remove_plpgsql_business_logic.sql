-- Business logic lives in Java. The updated_at trigger and the three ticket quota functions written in PL/pgSQL are removed.
--   updated_at: set by the entities (@LastModifiedDate) once they exist. Until then nothing writes these tables.
--   quota:      a single atomic UPDATE in a repository query, the same statement the functions wrapped.
-- reject_modification() and the triggers on audit_logs and ledger_entries stay: they keep financial and audit rows append-only
-- even when someone runs SQL by hand.

-- CASCADE also drops the trg_<table>_updated_at trigger on every table that used the function.
DROP FUNCTION IF EXISTS set_updated_at() CASCADE;

DROP FUNCTION IF EXISTS reserve_ticket_quota(uuid, integer);
DROP FUNCTION IF EXISTS confirm_ticket_quota(uuid, integer);
DROP FUNCTION IF EXISTS release_ticket_quota(uuid, integer);
