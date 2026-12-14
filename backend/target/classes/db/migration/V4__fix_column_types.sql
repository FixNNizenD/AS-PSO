-- V4__fix_column_types.sql
-- Fix column type mismatches between entity mappings and V1 schema

ALTER TABLE map_nodes ALTER COLUMN difficulty TYPE INTEGER USING difficulty::INTEGER;
