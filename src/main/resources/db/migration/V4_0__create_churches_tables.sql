-- =============================================================================
--   CHURCHES (AND MISSION CENTRES) AND THEIR NAMES IN EACH LANGUAGE
-- =============================================================================
CREATE TABLE churches (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    type          VARCHAR(20)  NOT NULL,
    slug          VARCHAR(100) NOT NULL, -- the public URL: /churches/<slug>
    country_code  VARCHAR(2)   NOT NULL,
    city          VARCHAR(100) NOT NULL, -- local name ('Lisboa'); translated in church_translations
    address       VARCHAR(255),          -- empty for churches that meet in homes
    latitude      NUMERIC(8,6),          -- exact decimals as typed, about 11 cm of precision
    longitude     NUMERIC(9,6),
    contact_name  VARCHAR(100),          -- the contact needs a current consent (checked by the API)
    contact_email VARCHAR(254),          -- lowercase, like users.email
    contact_phone VARCHAR(30),
    created_at    TIMESTAMPTZ  NOT NULL, -- no DEFAULT: the API sets it from its Clock
    created_by    UUID,                  -- empty only for rows added by a migration
    updated_at    TIMESTAMPTZ  NOT NULL,
    updated_by    UUID,
    deleted_at    TIMESTAMPTZ,           -- set while the church is in the trash
    deleted_by    UUID,
    -- Trashed churches keep their slug, so restoring one never clashes with a newer church
    CONSTRAINT uq_churches_slug
        UNIQUE (slug),
    CONSTRAINT fk_churches_country
        FOREIGN KEY (country_code) REFERENCES countries (code) ON DELETE RESTRICT,
    CONSTRAINT fk_churches_created_by
        FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT fk_churches_updated_by
        FOREIGN KEY (updated_by) REFERENCES users (id),
    CONSTRAINT fk_churches_deleted_by
        FOREIGN KEY (deleted_by) REFERENCES users (id),
    CONSTRAINT chk_churches_type
        CHECK (type IN ('church', 'mission_center')),
    -- Lowercase words joined by single hyphens: 'torres-vedras', never 'Torres--Vedras-'
    CONSTRAINT chk_churches_slug_format
        CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT chk_churches_city_not_empty
        CHECK (LENGTH(TRIM(city)) > 0),
    -- Optional text is NULL when missing, never an empty string
    CONSTRAINT chk_churches_address_not_empty
        CHECK (address IS NULL OR LENGTH(TRIM(address)) > 0),
    CONSTRAINT chk_churches_contact_name_not_empty
        CHECK (contact_name IS NULL OR LENGTH(TRIM(contact_name)) > 0),
    CONSTRAINT chk_churches_contact_email_lowercase
        CHECK (contact_email IS NULL OR contact_email = LOWER(contact_email)),
    CONSTRAINT chk_churches_contact_phone_not_empty
        CHECK (contact_phone IS NULL OR LENGTH(TRIM(contact_phone)) > 0),
    -- A map position needs both numbers; a church without one simply has no marker
    CONSTRAINT chk_churches_position_both_or_neither
        CHECK ((latitude IS NULL) = (longitude IS NULL)),
    CONSTRAINT chk_churches_latitude_range
        CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_churches_longitude_range
        CHECK (longitude BETWEEN -180 AND 180),
    -- In the trash means both when and who
    CONSTRAINT chk_churches_trash_both_or_neither
        CHECK ((deleted_at IS NULL) = (deleted_by IS NULL))
);

-- Every translation is optional: the name falls back to English, the city to churches.city
CREATE TABLE church_translations (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    church_id     UUID         NOT NULL,
    language_code VARCHAR(2)   NOT NULL, -- the language the texts are written in
    name          VARCHAR(150),          -- the English one is required (checked by the API)
    city          VARCHAR(100),          -- only where it changes: 'Lisbon' for 'Lisboa'
    description   TEXT,                  -- written by the ministry; paragraphs split by a blank line
    CONSTRAINT fk_church_trans_church
        FOREIGN KEY (church_id) REFERENCES churches (id) ON DELETE CASCADE,
    CONSTRAINT fk_church_trans_language
        FOREIGN KEY (language_code) REFERENCES languages (code) ON DELETE RESTRICT,
    CONSTRAINT uq_church_translation
        UNIQUE (church_id, language_code),
    CONSTRAINT chk_church_trans_language_code
        CHECK (language_code ~ '^[a-z]{2}$'),
    -- A row with nothing translated is pointless: delete it instead
    CONSTRAINT chk_church_trans_not_blank
        CHECK (name IS NOT NULL OR city IS NOT NULL OR description IS NOT NULL),
    CONSTRAINT chk_church_trans_name_not_empty
        CHECK (name IS NULL OR LENGTH(TRIM(name)) > 0),
    CONSTRAINT chk_church_trans_city_not_empty
        CHECK (city IS NULL OR LENGTH(TRIM(city)) > 0),
    -- TEXT has no length of its own; a few paragraphs fit well within this
    CONSTRAINT chk_church_trans_description_length
        CHECK (description IS NULL OR LENGTH(TRIM(description)) BETWEEN 1 AND 4000)
);
