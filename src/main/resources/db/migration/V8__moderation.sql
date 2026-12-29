CREATE TABLE player_ban (
    id          uuid PRIMARY KEY,
    player_id   uuid        NOT NULL,
    username    text,
    scope       text        NOT NULL CHECK (scope IN ('GAME', 'DISCORD', 'GAME_AND_DISCORD')),
    reason      text        NOT NULL,
    notes       text,
    issued_by   uuid,
    created_at  timestamptz NOT NULL,
    expires_at  timestamptz,
    lifted_at   timestamptz,
    lifted_by   uuid,
    lift_reason text,
    CHECK (expires_at > created_at),
    CHECK (lifted_at IS NOT NULL OR (lifted_by IS NULL AND lift_reason IS NULL))
);
CREATE INDEX player_ban_player ON player_ban (player_id);
COMMENT ON TABLE player_ban IS 'A ban given to a player, kept after it ends';
COMMENT ON COLUMN player_ban.username IS 'The player''s name when banned, if known';
COMMENT ON COLUMN player_ban.scope IS 'GAME, DISCORD or GAME_AND_DISCORD';
COMMENT ON COLUMN player_ban.reason IS 'Why, as told to the player';
COMMENT ON COLUMN player_ban.notes IS 'For staff only';
COMMENT ON COLUMN player_ban.issued_by IS 'The player who gave the ban, or null for the server itself';
COMMENT ON COLUMN player_ban.expires_at IS 'When the ban ends by itself, or null if it never does';
COMMENT ON COLUMN player_ban.lifted_at IS 'When the ban was ended by staff';
COMMENT ON COLUMN player_ban.lifted_by IS 'The player who lifted the ban, or null for the server itself or if unknown';

CREATE TABLE player_warning (
    id         uuid PRIMARY KEY,
    player_id  uuid        NOT NULL,
    username   text,
    reason     text        NOT NULL,
    notes      text,
    issued_by  uuid,
    created_at timestamptz NOT NULL
);
CREATE INDEX player_warning_player ON player_warning (player_id);
COMMENT ON TABLE player_warning IS 'A warning given to a player';
COMMENT ON COLUMN player_warning.username IS 'The player''s name when warned, if known';
COMMENT ON COLUMN player_warning.reason IS 'Why, as told to the player';
COMMENT ON COLUMN player_warning.notes IS 'For staff only';
COMMENT ON COLUMN player_warning.issued_by IS 'The player who gave the warning, or null for the server itself';
