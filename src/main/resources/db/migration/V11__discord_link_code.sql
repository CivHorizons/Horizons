CREATE TABLE discord_link_code (
    id         uuid PRIMARY KEY,
    player_id  uuid        NOT NULL UNIQUE,
    code       text        NOT NULL UNIQUE,
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL,
    CHECK (expires_at > created_at)
);
COMMENT ON TABLE discord_link_code IS 'A code a player can link their Discord account with';
COMMENT ON COLUMN discord_link_code.id IS 'Never used again, unlike the code itself';
