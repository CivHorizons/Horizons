CREATE TABLE player_task (
    player_id    uuid,
    task_list    text,
    task         text,
    completed_at timestamptz NOT NULL,
    PRIMARY KEY (player_id, task_list, task)
);
COMMENT ON TABLE player_task IS 'A task from one of the task lists that a player has done';
COMMENT ON COLUMN player_task.task_list IS 'The list''s id, such as getting-started';
COMMENT ON COLUMN player_task.task IS 'The task''s id within its list, such as JOIN_GROUP';
