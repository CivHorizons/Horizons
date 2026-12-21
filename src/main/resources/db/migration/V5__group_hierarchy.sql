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
