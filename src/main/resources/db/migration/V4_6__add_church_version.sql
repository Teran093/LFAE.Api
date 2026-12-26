-- =============================================================================
--   CHURCHES: a version, so nobody overwrites another person's changes
-- =============================================================================
-- Goes up each time the church's form is saved. The form sends back the version it opened, and an
-- older one is refused. Not updated_at: photos change it too, and they aren't in the form
ALTER TABLE churches
    ADD COLUMN version INTEGER NOT NULL DEFAULT 1;
