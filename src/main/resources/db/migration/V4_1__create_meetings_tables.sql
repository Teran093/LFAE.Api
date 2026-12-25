-- =============================================================================
--   MEETING TYPES (A CATALOG SHARED BY EVERY CHURCH) AND EACH CHURCH'S MEETINGS
-- =============================================================================
-- A type is only its names: "Youth meeting" is written and translated once for every church
CREATE TABLE meeting_types (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid()
);

CREATE TABLE meeting_type_translations (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    meeting_type_id UUID         NOT NULL,
    language_code   VARCHAR(2)   NOT NULL, -- the language the name is written in
    name            VARCHAR(100) NOT NULL, -- the English one is required (checked by the API)
    CONSTRAINT fk_meeting_type_trans_type
        FOREIGN KEY (meeting_type_id) REFERENCES meeting_types (id) ON DELETE CASCADE,
    CONSTRAINT fk_meeting_type_trans_language
        FOREIGN KEY (language_code) REFERENCES languages (code) ON DELETE RESTRICT,
    CONSTRAINT uq_meeting_type_translation
        UNIQUE (meeting_type_id, language_code),
    CONSTRAINT chk_meeting_type_trans_language_code
        CHECK (language_code ~ '^[a-z]{2}$'),
    CONSTRAINT chk_meeting_type_trans_name_not_empty
        CHECK (LENGTH(TRIM(name)) > 0)
);

-- Two types can't share a name in the same language ("Youth meeting" and "youth meeting ")
CREATE UNIQUE INDEX uq_meeting_type_trans_name
    ON meeting_type_translations (language_code, LOWER(TRIM(name)));

CREATE TABLE church_meetings (
    id              UUID     PRIMARY KEY DEFAULT gen_random_uuid(),
    church_id       UUID     NOT NULL,
    meeting_type_id UUID     NOT NULL,
    weekday         SMALLINT NOT NULL, -- ISO: 1 = Monday ... 7 = Sunday, like Java's DayOfWeek
    start_time      TIME     NOT NULL, -- the church's local time, no time zone
    CONSTRAINT fk_church_meetings_church
        FOREIGN KEY (church_id) REFERENCES churches (id) ON DELETE CASCADE,
    -- A type used by any church can't be deleted: replace it with another type first
    CONSTRAINT fk_church_meetings_type
        FOREIGN KEY (meeting_type_id) REFERENCES meeting_types (id) ON DELETE RESTRICT,
    CONSTRAINT uq_church_meeting
        UNIQUE (church_id, meeting_type_id, weekday, start_time),
    CONSTRAINT chk_church_meetings_weekday
        CHECK (weekday BETWEEN 1 AND 7)
);

-- How many churches use each type (the catalog page) without reading every meeting
CREATE INDEX idx_church_meetings_type
    ON church_meetings (meeting_type_id);
