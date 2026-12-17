-- V9__add_node_title.sql
-- Node display title is separate from the task question stored in task_config.question.
-- Existing nodes keep their current visible label by copying question into title.

ALTER TABLE map_nodes ADD COLUMN IF NOT EXISTS title VARCHAR(255);

UPDATE map_nodes
SET title = COALESCE(
    NULLIF(title, ''),
    NULLIF(task_config->>'question', ''),
    'Узел ' || node_id::TEXT
);
