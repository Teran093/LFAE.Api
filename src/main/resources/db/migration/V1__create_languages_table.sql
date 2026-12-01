-- =============================================================================
--   LANGUAGES (ISO 639-1) AND THEIR NAMES IN EACH LANGUAGE
-- =============================================================================
CREATE TABLE languages (
    code       VARCHAR(2) PRIMARY KEY, -- ISO 639-1, lowercase ('es')
    active     BOOLEAN    NOT NULL DEFAULT TRUE,
    is_default BOOLEAN    NOT NULL DEFAULT FALSE,
    CONSTRAINT chk_languages_code
        CHECK (code ~ '^[a-z]{2}$')
);

-- Only one language can be the default at any time
CREATE UNIQUE INDEX uq_languages_single_default
    ON languages (is_default)
    WHERE is_default = TRUE;

CREATE TABLE language_translations (
    id                    UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    language_code         VARCHAR(2)  NOT NULL, -- the language being named
    display_language_code VARCHAR(2)  NOT NULL, -- the language the name is written in
    name                  VARCHAR(50) NOT NULL,
    CONSTRAINT fk_lang_trans_language
        FOREIGN KEY (language_code) REFERENCES languages (code) ON DELETE CASCADE,
    CONSTRAINT fk_lang_trans_display_language
        FOREIGN KEY (display_language_code) REFERENCES languages (code) ON DELETE RESTRICT,
    CONSTRAINT uq_language_translation
        UNIQUE (language_code, display_language_code),
    CONSTRAINT chk_lang_trans_language_code
        CHECK (language_code ~ '^[a-z]{2}$'),
    CONSTRAINT chk_lang_trans_display_code
        CHECK (display_language_code ~ '^[a-z]{2}$'),
    CONSTRAINT chk_lang_trans_name_not_empty
        CHECK (LENGTH(TRIM(name)) > 0)
);

-- =============================================================================
--   SEED DATA
-- =============================================================================
-- The site starts in English only; the dashboard activates the other languages
INSERT INTO languages (code, active, is_default)
VALUES ('en', TRUE,  TRUE),
       ('es', FALSE, FALSE),
       ('pt', FALSE, FALSE),
       ('fr', FALSE, FALSE),
       ('de', FALSE, FALSE),
       ('it', FALSE, FALSE);

INSERT INTO language_translations (language_code, display_language_code, name)
VALUES -- In English
       ('en', 'en', 'English'),
       ('es', 'en', 'Spanish'),
       ('pt', 'en', 'Portuguese'),
       ('fr', 'en', 'French'),
       ('de', 'en', 'German'),
       ('it', 'en', 'Italian'),

       -- In Spanish
       ('en', 'es', 'Inglés'),
       ('es', 'es', 'Español'),
       ('pt', 'es', 'Portugués'),
       ('fr', 'es', 'Francés'),
       ('de', 'es', 'Alemán'),
       ('it', 'es', 'Italiano'),

       -- In Portuguese
       ('en', 'pt', 'Inglês'),
       ('es', 'pt', 'Espanhol'),
       ('pt', 'pt', 'Português'),
       ('fr', 'pt', 'Francês'),
       ('de', 'pt', 'Alemão'),
       ('it', 'pt', 'Italiano'),

       -- In French
       ('en', 'fr', 'Anglais'),
       ('es', 'fr', 'Espagnol'),
       ('pt', 'fr', 'Portugais'),
       ('fr', 'fr', 'Français'),
       ('de', 'fr', 'Allemand'),
       ('it', 'fr', 'Italien'),

       -- In German
       ('en', 'de', 'Englisch'),
       ('es', 'de', 'Spanisch'),
       ('pt', 'de', 'Portugiesisch'),
       ('fr', 'de', 'Französisch'),
       ('de', 'de', 'Deutsch'),
       ('it', 'de', 'Italienisch'),

       -- In Italian
       ('en', 'it', 'Inglese'),
       ('es', 'it', 'Spagnolo'),
       ('pt', 'it', 'Portoghese'),
       ('fr', 'it', 'Francese'),
       ('de', 'it', 'Tedesco'),
       ('it', 'it', 'Italiano');
