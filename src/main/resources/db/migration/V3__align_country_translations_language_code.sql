-- =============================================================================
--   Align country_translations.language_code with languages.code (ISO 639-1)
-- =============================================================================
-- The FK points to languages.code (VARCHAR(2), lowercase), so regional codes
-- such as 'es-ES' could never be stored: match the column and its check.
ALTER TABLE country_translations
    DROP CONSTRAINT chk_language_code_format;

ALTER TABLE country_translations
    ALTER COLUMN language_code TYPE VARCHAR(2);

ALTER TABLE country_translations
    ADD CONSTRAINT chk_country_trans_language_code
        CHECK (language_code ~ '^[a-z]{2}$');
