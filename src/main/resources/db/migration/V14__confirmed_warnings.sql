ALTER TABLE player_warning ADD COLUMN confirmed_at timestamptz;
COMMENT ON COLUMN player_warning.confirmed_at IS 'When the player confirmed that they read it, or null if they haven''t';
