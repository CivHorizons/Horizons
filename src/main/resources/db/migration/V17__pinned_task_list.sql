CREATE TABLE player_pinned_task_list (
    player_id uuid PRIMARY KEY,
    task_list text
);
COMMENT ON TABLE player_pinned_task_list IS 'The task list a player chose to keep on their screen';
COMMENT ON COLUMN player_pinned_task_list.task_list IS 'The list''s id, such as getting-started. Null if they chose to have none';
