CREATE TABLE horizons_group (
    id         uuid PRIMARY KEY,
    name       text        NOT NULL,
    deleted    boolean     NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE horizons_group IS 'A team of players';

CREATE TABLE group_role (
    id          uuid PRIMARY KEY,
    group_id    uuid        NOT NULL REFERENCES horizons_group ON DELETE CASCADE,
    name        text        NOT NULL,
    kind        text        NOT NULL CHECK (kind IN ('OWNER', 'MEMBER', 'CUSTOM')),
    rank        int         NOT NULL,
    permissions text[]      NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX group_role_group ON group_role (group_id);
COMMENT ON TABLE group_role IS 'A role within a group';
COMMENT ON COLUMN group_role.rank IS '0 is the highest. Owner is always first and Member always last';
COMMENT ON COLUMN group_role.permissions IS 'Names of the granted permissions';

CREATE TABLE group_member (
    group_id   uuid        NOT NULL REFERENCES horizons_group ON DELETE CASCADE,
    player_id  uuid        NOT NULL,
    role_id    uuid        NOT NULL REFERENCES group_role ON DELETE CASCADE,
    username   text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (group_id, player_id)
);
CREATE INDEX group_member_player ON group_member (player_id);
COMMENT ON TABLE group_member IS 'A player in a group';
COMMENT ON COLUMN group_member.role_id IS 'Members hold exactly one role';
COMMENT ON COLUMN group_member.created_at IS 'When the player joined the group';

CREATE TABLE group_invite (
    id          uuid PRIMARY KEY,
    group_id    uuid        NOT NULL REFERENCES horizons_group ON DELETE CASCADE,
    player_id   uuid        NOT NULL,
    inviter_id  uuid        NOT NULL,
    username    text        NOT NULL,
    created_at  timestamptz NOT NULL,
    accepted_at timestamptz,
    declined_at timestamptz,
    revoked_at  timestamptz,
    revoked_by  uuid,
    CHECK (num_nonnulls(accepted_at, declined_at, revoked_at) <= 1),
    CHECK ((revoked_at IS NULL) = (revoked_by IS NULL))
);
CREATE UNIQUE INDEX group_invite_pending ON group_invite (group_id, player_id)
    WHERE accepted_at IS NULL AND declined_at IS NULL AND revoked_at IS NULL;
CREATE INDEX group_invite_player ON group_invite (player_id);
COMMENT ON TABLE group_invite IS 'An invitation for a player to join a group';
COMMENT ON COLUMN group_invite.accepted_at IS 'When the player accepted the invite';
COMMENT ON COLUMN group_invite.declined_at IS 'When the player declined the invite';
COMMENT ON COLUMN group_invite.revoked_at IS 'When a group member withdrew the invite';
COMMENT ON COLUMN group_invite.username IS 'The invited player''s name when invited';
COMMENT ON INDEX group_invite_pending IS 'A player has at most one pending invite to a group';

CREATE TABLE reinforcement (
    world_id   uuid        NOT NULL,
    x          int         NOT NULL,
    y          int         NOT NULL,
    z          int         NOT NULL,
    section_x  int GENERATED ALWAYS AS (x >> 5) STORED,
    section_y  int GENERATED ALWAYS AS (y >> 5) STORED,
    section_z  int GENERATED ALWAYS AS (z >> 5) STORED,
    group_id   uuid        NOT NULL REFERENCES horizons_group,
    material   text        NOT NULL,
    health     real        NOT NULL,
    max_health real        NOT NULL,
    block_id   text        NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (world_id, x, y, z)
);
CREATE INDEX reinforcement_section ON reinforcement (world_id, section_x, section_y, section_z);
CREATE INDEX reinforcement_group ON reinforcement (group_id);
COMMENT ON TABLE reinforcement IS 'A reinforced block';
COMMENT ON COLUMN reinforcement.x IS 'World X coordinate of the block, or of its origin for multi-block blocks';
COMMENT ON COLUMN reinforcement.y IS 'World Y coordinate of the block, or of its origin for multi-block blocks';
COMMENT ON COLUMN reinforcement.z IS 'World Z coordinate of the block, or of its origin for multi-block blocks';
COMMENT ON COLUMN reinforcement.section_x IS 'Chunk section X coordinate of the block';
COMMENT ON COLUMN reinforcement.section_y IS 'Chunk section Y coordinate of the block';
COMMENT ON COLUMN reinforcement.section_z IS 'Chunk section Z coordinate of the block';
