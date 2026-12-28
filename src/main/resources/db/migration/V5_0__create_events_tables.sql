-- =============================================================================
--   EVENTS, THEIR TEXTS IN EACH LANGUAGE AND THEIR COVER
-- =============================================================================
CREATE TABLE events (
    id               UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    slug             VARCHAR(100) NOT NULL, -- the public URL: /events/<slug>
    published        BOOLEAN      NOT NULL DEFAULT FALSE, -- a draft is only seen in the dashboard
    -- Local days and times of the place, with no time zone: people read them as they are written
    start_date       DATE         NOT NULL,
    end_date         DATE,                  -- the last day; empty for one-day events
    start_time       TIME,                  -- on the first day
    end_time         TIME,                  -- on the last day
    -- The place: a church, or one of its own (a rented hall), never both
    church_id        UUID,
    venue            VARCHAR(150),          -- the name of the place: 'Hotel Example'
    address          VARCHAR(255),
    city             VARCHAR(100),          -- local name ('Lisboa'); translated in event_translations
    country_code     VARCHAR(2),
    latitude         NUMERIC(8,6),
    longitude        NUMERIC(9,6),
    registration     VARCHAR(20)  NOT NULL,
    registration_url VARCHAR(500),          -- the form; kept when registration closes
    created_at       TIMESTAMPTZ  NOT NULL, -- no DEFAULT: the API sets it from its Clock
    created_by       UUID,                  -- empty only for rows added by a migration
    updated_at       TIMESTAMPTZ  NOT NULL,
    updated_by       UUID,
    version          INTEGER      NOT NULL DEFAULT 1, -- goes up each time the form is saved, like churches
    deleted_at       TIMESTAMPTZ,           -- set while the event is in the trash
    deleted_by       UUID,
    -- Trashed events keep their slug, so restoring one never clashes with a newer event
    CONSTRAINT uq_events_slug
        UNIQUE (slug),
    -- RESTRICT: before a church is deleted for good, the API copies its place to its past events
    CONSTRAINT fk_events_church
        FOREIGN KEY (church_id) REFERENCES churches (id) ON DELETE RESTRICT,
    CONSTRAINT fk_events_country
        FOREIGN KEY (country_code) REFERENCES countries (code) ON DELETE RESTRICT,
    CONSTRAINT fk_events_created_by
        FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT fk_events_updated_by
        FOREIGN KEY (updated_by) REFERENCES users (id),
    CONSTRAINT fk_events_deleted_by
        FOREIGN KEY (deleted_by) REFERENCES users (id),
    CONSTRAINT chk_events_slug_format
        CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT chk_events_end_date
        CHECK (end_date > start_date),
    CONSTRAINT chk_events_end_time_needs_start
        CHECK (end_time IS NULL OR start_time IS NOT NULL),
    -- An event that ends after midnight ends on the next day
    CONSTRAINT chk_events_one_day_times
        CHECK (end_date IS NOT NULL OR end_time > start_time),
    -- At a church, nothing of its own; otherwise, at least the city and the country
    CONSTRAINT chk_events_place
        CHECK (CASE
                   WHEN church_id IS NULL THEN city IS NOT NULL AND country_code IS NOT NULL
                   ELSE num_nonnulls(venue, address, city, country_code, latitude, longitude) = 0
               END),
    -- Optional text is NULL when missing, never an empty string
    CONSTRAINT chk_events_venue_not_empty
        CHECK (venue IS NULL OR LENGTH(TRIM(venue)) > 0),
    CONSTRAINT chk_events_address_not_empty
        CHECK (address IS NULL OR LENGTH(TRIM(address)) > 0),
    CONSTRAINT chk_events_city_not_empty
        CHECK (city IS NULL OR LENGTH(TRIM(city)) > 0),
    CONSTRAINT chk_events_position_both_or_neither
        CHECK ((latitude IS NULL) = (longitude IS NULL)),
    CONSTRAINT chk_events_latitude_range
        CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_events_longitude_range
        CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT chk_events_registration
        CHECK (registration IN ('not_needed', 'coming_soon', 'open', 'closed')),
    CONSTRAINT chk_events_open_needs_url
        CHECK (registration <> 'open' OR registration_url IS NOT NULL),
    CONSTRAINT chk_events_not_needed_has_no_url
        CHECK (registration <> 'not_needed' OR registration_url IS NULL),
    -- The website puts it in a link: never 'javascript:' or a page without encryption
    CONSTRAINT chk_events_registration_url_https
        CHECK (registration_url LIKE 'https://_%'),
    -- In the trash means both when and who
    CONSTRAINT chk_events_trash_both_or_neither
        CHECK ((deleted_at IS NULL) = (deleted_by IS NULL))
);

-- Every translation is optional: the texts fall back to English, the city to events.city
CREATE TABLE event_translations (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id      UUID         NOT NULL,
    language_code VARCHAR(2)   NOT NULL, -- the language the texts are written in
    title         VARCHAR(150),          -- the English one is required (checked by the API)
    summary       VARCHAR(300),          -- one or two sentences, for the lists
    description   TEXT,                  -- paragraphs split by a blank line
    city          VARCHAR(100),          -- only for a place of its own, and only where it changes
    CONSTRAINT fk_event_trans_event
        FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE CASCADE,
    CONSTRAINT fk_event_trans_language
        FOREIGN KEY (language_code) REFERENCES languages (code) ON DELETE RESTRICT,
    CONSTRAINT uq_event_translation
        UNIQUE (event_id, language_code),
    CONSTRAINT chk_event_trans_language_code
        CHECK (language_code ~ '^[a-z]{2}$'),
    CONSTRAINT chk_event_trans_not_blank
        CHECK (num_nonnulls(title, summary, description, city) > 0),
    CONSTRAINT chk_event_trans_title_not_empty
        CHECK (title IS NULL OR LENGTH(TRIM(title)) > 0),
    CONSTRAINT chk_event_trans_summary_not_empty
        CHECK (summary IS NULL OR LENGTH(TRIM(summary)) > 0),
    CONSTRAINT chk_event_trans_description_length
        CHECK (description IS NULL OR LENGTH(TRIM(description)) BETWEEN 1 AND 4000),
    CONSTRAINT chk_event_trans_city_not_empty
        CHECK (city IS NULL OR LENGTH(TRIM(city)) > 0)
);

-- One optional cover per event. A gallery, if it's ever needed, adds kind and position as in church_images
CREATE TABLE event_images (
    image_id UUID PRIMARY KEY, -- an image belongs to one event only
    event_id UUID NOT NULL,
    CONSTRAINT uq_event_images_single_cover
        UNIQUE (event_id),
    CONSTRAINT fk_event_images_image
        FOREIGN KEY (image_id) REFERENCES images (id) ON DELETE CASCADE,
    -- RESTRICT: the API deletes the image first, then its file after the commit
    CONSTRAINT fk_event_images_event
        FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE RESTRICT
);
