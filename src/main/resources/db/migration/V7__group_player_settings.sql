CREATE TABLE group_player_settings (
    player_id     uuid    NOT NULL,
    group_id      uuid    NOT NULL REFERENCES horizons_group ON DELETE CASCADE,
    alerts_muted  boolean NOT NULL DEFAULT false,
    hidden_on_map boolean NOT NULL DEFAULT false,
    PRIMARY KEY (player_id, group_id)
);
COMMENT ON TABLE group_player_settings IS 'A player''s own settings for one of their groups';

INSERT INTO group_player_settings (player_id, group_id, alerts_muted)
SELECT player_id, group_id, true FROM surveillance_mute;
DROP TABLE surveillance_mute;
