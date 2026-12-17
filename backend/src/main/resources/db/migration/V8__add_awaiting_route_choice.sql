-- V8__add_awaiting_route_choice.sql
-- Add awaiting_route_choice flag to gameplay_state for participant route selection

ALTER TABLE gameplay_state ADD COLUMN IF NOT EXISTS awaiting_route_choice BOOLEAN NOT NULL DEFAULT FALSE;
