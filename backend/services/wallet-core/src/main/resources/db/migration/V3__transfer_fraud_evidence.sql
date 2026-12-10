-- Fraud evidence next to the money it judged.
--
-- The decision was already kept on the transfer; the score and the reasons were not, so a flagged
-- transfer's explanation disappeared with the fraud service's in-memory evaluations. Both columns
-- are nullable: rows written before this migration keep null, and the fail-open path has no
-- evaluation to store. No backfill.
ALTER TABLE transfers ADD COLUMN fraud_score INT;
ALTER TABLE transfers ADD COLUMN fraud_reasons JSONB;
