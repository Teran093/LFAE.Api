-- =============================================================================
--   CONSENTS OUTLIVE THEIR CHURCH, AND SAY WHEN THEY STOPPED COUNTING
-- =============================================================================
-- Deleting a church for good keeps its consents as proof, with the church's name copied. The weekly
-- housekeeping deletes consents ended longer ago than lfae.consents.keep-for.
ALTER TABLE consents
    ADD COLUMN church_name VARCHAR(150), -- copied when the church is deleted for good
    ADD COLUMN ended_at    TIMESTAMPTZ;  -- withdrawn, replaced by a newer consent, or its church deleted

-- Consents recorded before this migration: a withdrawn one ended then; an older one ended when the
-- next one for the same church was recorded
UPDATE consents SET ended_at = withdrawn_at WHERE withdrawn_at IS NOT NULL;
UPDATE consents c
SET ended_at = next.recorded_at
FROM (SELECT id, LEAD(recorded_at) OVER (PARTITION BY church_id ORDER BY recorded_at) AS recorded_at
      FROM consents) next
WHERE c.id = next.id AND c.ended_at IS NULL AND next.recorded_at IS NOT NULL;

-- Deleting the church empties church_id instead of being refused
ALTER TABLE consents
    DROP CONSTRAINT fk_consents_church,
    ADD CONSTRAINT fk_consents_church
        FOREIGN KEY (church_id) REFERENCES churches (id) ON DELETE SET NULL;

-- A church contact consent names its church: by id while it exists, by its copied name afterwards
ALTER TABLE consents
    DROP CONSTRAINT chk_consents_church_target,
    ADD CONSTRAINT chk_consents_church_target
        CHECK ((purpose = 'church_contact') = (church_id IS NOT NULL OR church_name IS NOT NULL)),
    -- Without its church, a consent can only have ended
    ADD CONSTRAINT chk_consents_no_church_means_ended
        CHECK (church_id IS NOT NULL OR ended_at IS NOT NULL),
    -- Withdrawing it ends it too
    ADD CONSTRAINT chk_consents_withdrawn_means_ended
        CHECK (withdrawn_at IS NULL OR ended_at IS NOT NULL),
    ADD CONSTRAINT chk_consents_church_name_not_empty
        CHECK (church_name IS NULL OR LENGTH(TRIM(church_name)) > 0);

-- The housekeeping's "ended longer ago than" query
CREATE INDEX idx_consents_ended_at
    ON consents (ended_at)
    WHERE ended_at IS NOT NULL;
