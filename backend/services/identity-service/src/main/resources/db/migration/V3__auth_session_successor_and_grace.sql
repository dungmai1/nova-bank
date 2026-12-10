-- A rotation now records the session it was exchanged for (successor_id) and the one grace sibling
-- its token may still claim (grace_used_at).
--
-- Rows rotated before this migration have no successor, and no way to prove the family behind them
-- still works: they are read as REUSE (strict), never as a grace hit. Both columns are nullable,
-- with no default and no backfill, so such a row keeps NULL for both.
ALTER TABLE auth_sessions ADD COLUMN successor_id UUID;
ALTER TABLE auth_sessions ADD COLUMN grace_used_at TIMESTAMPTZ;
