-- V5__add_created_at_to_session_participants.sql
-- Add created_at column to session_participants (required by Auditable mapped superclass)

ALTER TABLE session_participants ADD COLUMN IF NOT EXISTS created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
