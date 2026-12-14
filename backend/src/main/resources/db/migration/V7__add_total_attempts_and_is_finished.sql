-- V7__add_total_attempts_and_is_finished.sql
-- Add columns missing from V1 schema but required by SessionParticipant entity

ALTER TABLE session_participants ADD COLUMN IF NOT EXISTS total_attempts INT NOT NULL DEFAULT 0;
ALTER TABLE session_participants ADD COLUMN IF NOT EXISTS is_finished BOOLEAN NOT NULL DEFAULT FALSE;
