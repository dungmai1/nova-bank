-- Why a session was revoked: ROTATED (refresh rotation), LOGOUT, REUSE (reuse detected).
-- Rows revoked before this column existed keep NULL and are never treated as rotated.
ALTER TABLE auth_sessions ADD COLUMN revoked_reason VARCHAR(20);
