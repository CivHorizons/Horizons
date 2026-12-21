-- "/" will separate the names in a group's path
UPDATE horizons_group SET name = replace(name, '/', '-'), updated_at = now() WHERE name LIKE '%/%';

-- Keep the oldest active group's name and number the rest: Name-2, Name-3...
WITH ranked AS (
    SELECT id, name, row_number() OVER (PARTITION BY lower(name) ORDER BY created_at, id) AS n
    FROM horizons_group
    WHERE NOT deleted
)
UPDATE horizons_group g
SET name = left(ranked.name, 32 - length('-' || ranked.n)) || '-' || ranked.n, updated_at = now()
FROM ranked
WHERE g.id = ranked.id AND ranked.n > 1;

CREATE UNIQUE INDEX horizons_group_name ON horizons_group (lower(name)) WHERE NOT deleted;
COMMENT ON INDEX horizons_group_name IS 'Active groups have unique names, ignoring case';
