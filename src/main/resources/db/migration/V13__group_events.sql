CREATE TABLE group_event (
    id            uuid PRIMARY KEY,
    group_id      uuid        NOT NULL REFERENCES horizons_group ON DELETE CASCADE,
    kind          text        NOT NULL
        CHECK (kind IN ('JOINED', 'LEFT', 'REMOVED', 'SUPERSEDED', 'ROLE_CHANGED', 'DELETED')),
    at            timestamptz NOT NULL,
    actor_id      uuid,
    player_id     uuid,
    username      text,
    previous_role text,
    role          text,
    is_member     boolean,
    CHECK ((player_id IS NULL) = (kind = 'DELETED')),
    CHECK ((player_id IS NULL) = (username IS NULL)),
    CHECK ((player_id IS NULL) = (is_member IS NULL))
);

CREATE INDEX group_event_group ON group_event (group_id, at);
CREATE INDEX group_event_player ON group_event (player_id, at);

COMMENT ON TABLE group_event IS 'A change to a group or its members, kept for good';
COMMENT ON COLUMN group_event.kind IS 'JOINED, LEFT, REMOVED, SUPERSEDED (the player belongs through a parent group instead), ROLE_CHANGED or DELETED';
COMMENT ON COLUMN group_event.actor_id IS 'The player who did it, or null if unknown';
COMMENT ON COLUMN group_event.player_id IS 'The member it happened to, or null if it was the group itself';
COMMENT ON COLUMN group_event.username IS 'The member''s name at the time';
COMMENT ON COLUMN group_event.previous_role IS 'Name of the role the member had before, or null if they are new';
COMMENT ON COLUMN group_event.role IS 'Name of the role the member has since, or null if they lost their membership';
COMMENT ON COLUMN group_event.is_member IS 'Whether the member has a membership of their own on the group since, rather than none or only one through a parent';

-- What is known from before this was recorded
INSERT INTO group_event (id, group_id, kind, at, player_id, username, role, is_member)
SELECT gen_random_uuid(), m.group_id, 'JOINED', m.created_at, m.player_id, m.username, r.name, true
FROM group_member m JOIN group_role r ON r.id = m.role_id;

INSERT INTO group_event (id, group_id, kind, at)
SELECT gen_random_uuid(), id, 'DELETED', updated_at FROM horizons_group WHERE deleted;
