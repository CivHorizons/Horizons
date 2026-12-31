CREATE TABLE offense (
    id   text PRIMARY KEY,
    name text NOT NULL
);
COMMENT ON TABLE offense IS 'A standard offense, kept after it''s removed from the config';
COMMENT ON COLUMN offense.id IS 'What bans and warnings for it are saved with';
COMMENT ON COLUMN offense.name IS 'As shown to players';
