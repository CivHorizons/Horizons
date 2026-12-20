CREATE TABLE aegis (
    id         uuid PRIMARY KEY,
    world_id   uuid        NOT NULL,
    x          int         NOT NULL,
    y          int         NOT NULL,
    z          int         NOT NULL,
    kind       text        NOT NULL CHECK (kind IN ('FRONTIER', 'CITADEL', 'VAULT')),
    group_id   uuid        NOT NULL REFERENCES horizons_group,
    damage     real        NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (world_id, x, y, z)
);
COMMENT ON TABLE aegis IS 'An active Aegis block';
COMMENT ON COLUMN aegis.id IS 'Identifies one activation of the block';
COMMENT ON COLUMN aegis.kind IS 'FRONTIER, CITADEL or VAULT';
COMMENT ON COLUMN aegis.damage IS 'Strength worn off the field';
