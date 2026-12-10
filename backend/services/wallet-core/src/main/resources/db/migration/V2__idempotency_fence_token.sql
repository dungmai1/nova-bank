-- A fencing token for idempotency reservations.
--
-- Reserve, reopen and reclaim each issue a fresh token; complete() and fail() must present the
-- token they were given. So a request whose key was reclaimed after the reclaim threshold can no
-- longer complete it: its money transaction updates 0 rows and rolls back whole. Existing rows get
-- a token too, so the invariant "a live reservation has a token" holds from the first start.
ALTER TABLE idempotency_keys
    ADD COLUMN fence_token UUID NOT NULL DEFAULT gen_random_uuid();
