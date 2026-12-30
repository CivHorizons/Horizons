ALTER TABLE player ADD COLUMN last_seen_at timestamptz;
COMMENT ON COLUMN player.last_seen_at IS 'When the player was last online, or null if they haven''t joined since this was recorded';

CREATE TABLE player_session (
    id         uuid PRIMARY KEY,
    player_id  uuid        NOT NULL,
    started_at timestamptz NOT NULL,
    ended_at   timestamptz,
    CHECK (ended_at >= started_at)
);
CREATE INDEX player_session_player ON player_session (player_id, started_at);
COMMENT ON TABLE player_session IS 'A stretch of time a player spent on the server';
COMMENT ON COLUMN player_session.ended_at IS 'When the player left, or null while they are online';
