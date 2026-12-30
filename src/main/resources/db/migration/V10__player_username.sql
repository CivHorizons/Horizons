ALTER TABLE player ADD COLUMN username text;
COMMENT ON COLUMN player.username IS 'The player''s name when last seen, or null if they haven''t joined since names were recorded';
