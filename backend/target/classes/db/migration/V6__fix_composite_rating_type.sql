-- V6__fix_composite_rating_type.sql
-- Fix composite_rating column type from NUMERIC(5,2) to DOUBLE PRECISION to match entity mapping

ALTER TABLE session_participants ALTER COLUMN composite_rating TYPE DOUBLE PRECISION USING composite_rating::DOUBLE PRECISION;
