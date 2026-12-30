ALTER TABLE player_ban ADD COLUMN offense text;
COMMENT ON COLUMN player_ban.offense IS 'The standard offense the ban is for, or null if it isn''t for one';

ALTER TABLE player_warning ADD COLUMN offense text;
COMMENT ON COLUMN player_warning.offense IS 'The standard offense the warning is for, or null if it isn''t for one';
