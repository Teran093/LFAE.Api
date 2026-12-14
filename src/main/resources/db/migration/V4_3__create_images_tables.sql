-- =============================================================================
--   IMAGES (FILES IN R2, THEIR DATA HERE) AND EACH CHURCH'S COVER AND GALLERY
-- =============================================================================
-- Generic: events will link the same table through their own event_images.
-- An image never changes: replacing one uploads a new file with a new id.
CREATE TABLE images (
    id           UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    storage_key  VARCHAR(200) NOT NULL, -- the file's key in storage: 'churches/<uuid>.webp'
    content_type VARCHAR(30)  NOT NULL,
    width        INTEGER      NOT NULL, -- stored for NgOptimizedImage, so the page doesn't jump
    height       INTEGER      NOT NULL,
    size_bytes   INTEGER      NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL, -- no DEFAULT: the API sets it from its Clock
    created_by   UUID,                  -- empty only for rows added by a migration
    CONSTRAINT uq_images_storage_key
        UNIQUE (storage_key),
    CONSTRAINT fk_images_created_by
        FOREIGN KEY (created_by) REFERENCES users (id),
    -- The browser converts uploads to WebP; a new format needs a new value here
    CONSTRAINT chk_images_content_type
        CHECK (content_type IN ('image/webp')),
    -- The widest allowed (a cover); the API applies the smaller limit for each use
    CONSTRAINT chk_images_width
        CHECK (width BETWEEN 1 AND 1920),
    CONSTRAINT chk_images_height
        CHECK (height > 0),
    -- At most 2 MB
    CONSTRAINT chk_images_size
        CHECK (size_bytes BETWEEN 1 AND 2097152)
);

-- Every text is optional per language: the English alt text is required (checked by the API)
CREATE TABLE image_translations (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    image_id      UUID         NOT NULL,
    language_code VARCHAR(2)   NOT NULL, -- the language the texts are written in
    alt_text      VARCHAR(250),          -- describes the scene, never names people
    caption       VARCHAR(150),          -- shown under the photo: 'Youth meeting'
    CONSTRAINT fk_image_trans_image
        FOREIGN KEY (image_id) REFERENCES images (id) ON DELETE CASCADE,
    CONSTRAINT fk_image_trans_language
        FOREIGN KEY (language_code) REFERENCES languages (code) ON DELETE RESTRICT,
    CONSTRAINT uq_image_translation
        UNIQUE (image_id, language_code),
    CONSTRAINT chk_image_trans_language_code
        CHECK (language_code ~ '^[a-z]{2}$'),
    CONSTRAINT chk_image_trans_not_blank
        CHECK (alt_text IS NOT NULL OR caption IS NOT NULL),
    CONSTRAINT chk_image_trans_alt_not_empty
        CHECK (alt_text IS NULL OR LENGTH(TRIM(alt_text)) > 0),
    CONSTRAINT chk_image_trans_caption_not_empty
        CHECK (caption IS NULL OR LENGTH(TRIM(caption)) > 0)
);

-- One optional cover per church, plus one gallery in the order chosen in the dashboard
CREATE TABLE church_images (
    image_id  UUID        PRIMARY KEY, -- an image belongs to one church only
    church_id UUID        NOT NULL,
    kind      VARCHAR(10) NOT NULL,
    position  SMALLINT,               -- the gallery order, from 0; empty for the cover
    CONSTRAINT fk_church_images_image
        FOREIGN KEY (image_id) REFERENCES images (id) ON DELETE CASCADE,
    -- RESTRICT: the API deletes a church's images first, then their files after the commit,
    -- so no row in images (or file in R2) is left behind without a church
    CONSTRAINT fk_church_images_church
        FOREIGN KEY (church_id) REFERENCES churches (id) ON DELETE RESTRICT,
    CONSTRAINT chk_church_images_kind
        CHECK (kind IN ('cover', 'gallery')),
    CONSTRAINT chk_church_images_position
        CHECK ((kind = 'cover') = (position IS NULL) AND (position IS NULL OR position >= 0)),
    -- DEFERRABLE: reordering swaps positions inside one transaction, checked only at the commit
    CONSTRAINT uq_church_images_position
        UNIQUE (church_id, position) DEFERRABLE INITIALLY DEFERRED
);

-- At most one cover per church
CREATE UNIQUE INDEX uq_church_images_single_cover
    ON church_images (church_id)
    WHERE kind = 'cover';
