CREATE TABLE surveillance_block (
    id                uuid PRIMARY KEY,
    world_id          uuid        NOT NULL,
    x                 int         NOT NULL,
    y                 int         NOT NULL,
    z                 int         NOT NULL,
    section_x         int GENERATED ALWAYS AS (x >> 5) STORED,
    section_y         int GENERATED ALWAYS AS (y >> 5) STORED,
    section_z         int GENERATED ALWAYS AS (z >> 5) STORED,
    kind              text        NOT NULL CHECK (kind IN ('SENTRY', 'SENTINEL')),
    group_id          uuid        NOT NULL REFERENCES horizons_group,
    name              text        NOT NULL,
    last_member_visit timestamptz NOT NULL,
    created_at        timestamptz NOT NULL,
    updated_at        timestamptz NOT NULL DEFAULT now(),
    UNIQUE (world_id, x, y, z)
);
CREATE INDEX surveillance_block_section ON surveillance_block (world_id, section_x, section_y, section_z);
CREATE INDEX surveillance_block_group ON surveillance_block (group_id);
COMMENT ON TABLE surveillance_block IS 'An active Sentry or Sentinel';
COMMENT ON COLUMN surveillance_block.id IS 'Identifies one activation of the block';
COMMENT ON COLUMN surveillance_block.kind IS 'SENTRY or SENTINEL';
COMMENT ON COLUMN surveillance_block.last_member_visit IS 'When a member of the group was last in range';

CREATE TABLE surveillance_log (
    id        uuid PRIMARY KEY,
    block_id  uuid        NOT NULL REFERENCES surveillance_block ON DELETE CASCADE,
    at        timestamptz NOT NULL,
    player_id uuid,
    username  text,
    action    text        NOT NULL,
    x         int         NOT NULL,
    y         int         NOT NULL,
    z         int         NOT NULL,
    detail    text
);
CREATE INDEX surveillance_log_block_at ON surveillance_log (block_id, at DESC);
COMMENT ON TABLE surveillance_log IS 'Something a Sentinel saw';
COMMENT ON COLUMN surveillance_log.player_id IS 'The player who did it';
COMMENT ON COLUMN surveillance_log.username IS 'The player''s name at the time';
COMMENT ON COLUMN surveillance_log.x IS 'World X coordinate where it happened';
COMMENT ON COLUMN surveillance_log.y IS 'World Y coordinate where it happened';
COMMENT ON COLUMN surveillance_log.z IS 'World Z coordinate where it happened';
COMMENT ON COLUMN surveillance_log.detail IS 'Further information, such as a block or the other party';

CREATE TABLE surveillance_mute (
    player_id uuid NOT NULL,
    group_id  uuid NOT NULL REFERENCES horizons_group ON DELETE CASCADE,
    PRIMARY KEY (player_id, group_id)
);
COMMENT ON TABLE surveillance_mute IS 'A group whose Sentries and Sentinels a player hears no alerts from';
