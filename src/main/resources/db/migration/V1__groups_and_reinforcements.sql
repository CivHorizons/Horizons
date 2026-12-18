-- Groups are shared by every world. They are only ever soft-deleted, so what they own keeps resolving.
CREATE TABLE horizons_group (
    id         uuid PRIMARY KEY,
    name       text        NOT NULL,
    deleted    boolean     NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- Ordered by rank, 0 being the highest. Owner is always first and Member always last.
CREATE TABLE group_role (
    id          uuid PRIMARY KEY,
    group_id    uuid        NOT NULL REFERENCES horizons_group ON DELETE CASCADE,
    name        text        NOT NULL,
    kind        text        NOT NULL CHECK (kind IN ('OWNER', 'MEMBER', 'CUSTOM')),
    rank        int         NOT NULL,
    -- Names of the granted permissions
    permissions text[]      NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX group_role_group ON group_role (group_id);

-- Members hold exactly one role. created_at is when they joined.
CREATE TABLE group_member (
    group_id   uuid        NOT NULL REFERENCES horizons_group ON DELETE CASCADE,
    player_id  uuid        NOT NULL,
    role_id    uuid        NOT NULL REFERENCES group_role ON DELETE CASCADE,
    username   text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (group_id, player_id)
);
CREATE INDEX group_member_player ON group_member (player_id);

-- A log of every invite: who invited whom, and how it ended. An invite with no outcome yet is pending.
CREATE TABLE group_invite (
    id          uuid PRIMARY KEY,
    group_id    uuid        NOT NULL REFERENCES horizons_group ON DELETE CASCADE,
    player_id   uuid        NOT NULL,
    inviter_id  uuid        NOT NULL,
    -- The invited player's name when invited
    username    text        NOT NULL,
    created_at  timestamptz NOT NULL,
    accepted_at timestamptz,
    declined_at timestamptz,
    revoked_at  timestamptz,
    revoked_by  uuid,
    CHECK (num_nonnulls(accepted_at, declined_at, revoked_at) <= 1),
    CHECK ((revoked_at IS NULL) = (revoked_by IS NULL))
);
-- A player has at most one pending invite to a group
CREATE UNIQUE INDEX group_invite_pending ON group_invite (group_id, player_id)
    WHERE accepted_at IS NULL AND declined_at IS NULL AND revoked_at IS NULL;
CREATE INDEX group_invite_player ON group_invite (player_id);

-- One reinforced block, at the origin of multi-block blocks
CREATE TABLE reinforcement (
    world_id   uuid        NOT NULL,
    x          int         NOT NULL,
    y          int         NOT NULL,
    z          int         NOT NULL,
    -- Chunk section coordinates. Sections are 32 blocks (ChunkUtil.BITS = 5), and >> floors negatives.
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
