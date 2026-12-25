-- =============================================================================
--   CONSENTS TO PUBLISH PERSONAL DATA (TODAY ONLY A CHURCH'S CONTACT)
-- =============================================================================
-- A church's contact needs a current consent: its latest row not withdrawn (checked by the API).
-- Changing the email or phone adds a new row; removing the contact sets withdrawn_at.
CREATE TABLE consents (
    id           UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    purpose      VARCHAR(30)  NOT NULL,
    church_id    UUID,                  -- one column per target, so each one has a foreign key
    given_at     DATE         NOT NULL, -- when the person gave it, as told by whoever records it
    note         VARCHAR(500) NOT NULL, -- how it was given or where the proof is kept
    recorded_at  TIMESTAMPTZ  NOT NULL, -- no DEFAULT: the API sets it from its Clock
    recorded_by  UUID,                  -- empty only for rows added by a migration
    withdrawn_at TIMESTAMPTZ,
    withdrawn_by UUID,
    -- RESTRICT: deleting a church for good must decide what happens to its consents (part 7)
    CONSTRAINT fk_consents_church
        FOREIGN KEY (church_id) REFERENCES churches (id) ON DELETE RESTRICT,
    CONSTRAINT fk_consents_recorded_by
        FOREIGN KEY (recorded_by) REFERENCES users (id),
    CONSTRAINT fk_consents_withdrawn_by
        FOREIGN KEY (withdrawn_by) REFERENCES users (id),
    -- A closed list: a new purpose comes with its own target column and its own check below
    CONSTRAINT chk_consents_purpose
        CHECK (purpose IN ('church_contact')),
    -- The target column must match the purpose: a church contact consent always names its church
    CONSTRAINT chk_consents_church_target
        CHECK ((purpose = 'church_contact') = (church_id IS NOT NULL)),
    CONSTRAINT chk_consents_note_not_empty
        CHECK (LENGTH(TRIM(note)) > 0),
    -- Withdrawn means both when and who
    CONSTRAINT chk_consents_withdrawn_both_or_neither
        CHECK ((withdrawn_at IS NULL) = (withdrawn_by IS NULL))
);

-- Finding a church's current consent: its rows, newest first
CREATE INDEX idx_consents_church
    ON consents (church_id, recorded_at DESC);
