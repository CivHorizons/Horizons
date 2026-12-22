ALTER TABLE horizons_group ADD COLUMN parent_id uuid REFERENCES horizons_group;
CREATE INDEX horizons_group_parent ON horizons_group (parent_id);
COMMENT ON COLUMN horizons_group.parent_id IS 'The group this is a subgroup of. Null for a top-level group';

-- "/" separates the names in a group's path
UPDATE horizons_group SET name = replace(name, '/', '-'), updated_at = now() WHERE name LIKE '%/%';

-- Every existing group is top-level. Keep the oldest active group's name and number the rest: Name-2, Name-3...
WITH ranked AS (
    SELECT id, name, row_number() OVER (PARTITION BY lower(name) ORDER BY created_at, id) AS n
    FROM horizons_group
    WHERE NOT deleted
)
UPDATE horizons_group g
SET name = left(ranked.name, 32 - length('-' || ranked.n)) || '-' || ranked.n, updated_at = now()
FROM ranked
WHERE g.id = ranked.id AND ranked.n > 1;

CREATE UNIQUE INDEX horizons_group_name ON horizons_group (parent_id, lower(name)) NULLS NOT DISTINCT WHERE NOT deleted;
COMMENT ON INDEX horizons_group_name IS 'Active groups have unique names among their siblings, ignoring case';

ALTER TABLE group_invite ADD COLUMN superseded_at timestamptz;
COMMENT ON COLUMN group_invite.superseded_at IS 'When the player joined a parent group, which already gives them this group';

ALTER TABLE group_invite DROP CONSTRAINT group_invite_check;
ALTER TABLE group_invite ADD CONSTRAINT group_invite_check
    CHECK (num_nonnulls(accepted_at, declined_at, revoked_at, superseded_at) <= 1);

DROP INDEX group_invite_pending;
CREATE UNIQUE INDEX group_invite_pending ON group_invite (group_id, player_id)
    WHERE accepted_at IS NULL AND declined_at IS NULL AND revoked_at IS NULL AND superseded_at IS NULL;
COMMENT ON INDEX group_invite_pending IS 'A player has at most one pending invite to a group';
