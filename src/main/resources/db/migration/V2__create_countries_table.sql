-- =============================================================================
--   COUNTRIES (ISO 3166-1 ALPHA-2) AND THEIR NAMES IN EACH LANGUAGE
-- =============================================================================
CREATE TABLE countries (
    code VARCHAR(2) PRIMARY KEY, -- ISO 3166-1 alpha-2, uppercase ('ES')
    CONSTRAINT chk_countries_code
        CHECK (code ~ '^[A-Z]{2}$')
);

CREATE TABLE country_translations (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    country_code  VARCHAR(2)   NOT NULL,
    language_code VARCHAR(2)   NOT NULL, -- the language the name is written in
    name          VARCHAR(100) NOT NULL,
    CONSTRAINT fk_country_trans_country
        FOREIGN KEY (country_code) REFERENCES countries (code) ON DELETE CASCADE,
    CONSTRAINT fk_country_trans_language
        FOREIGN KEY (language_code) REFERENCES languages (code) ON DELETE RESTRICT,
    CONSTRAINT uq_country_translation
        UNIQUE (country_code, language_code),
    CONSTRAINT chk_country_trans_language_code
        CHECK (language_code ~ '^[a-z]{2}$'),
    CONSTRAINT chk_country_trans_name_not_empty
        CHECK (LENGTH(TRIM(name)) > 0)
);

-- =============================================================================
--   SEED DATA
-- =============================================================================
INSERT INTO countries (code)
VALUES ('DE'),
       ('ES'),
       ('FR'),
       ('GB'),
       ('IT'),
       ('PT'),
       ('US');

-- US has no names yet: reads fall back to its code
INSERT INTO country_translations (country_code, language_code, name)
VALUES -- Germany
       ('DE', 'en', 'Germany'),
       ('DE', 'es', 'Alemania'),
       ('DE', 'pt', 'Alemanha'),
       ('DE', 'fr', 'Allemagne'),
       ('DE', 'de', 'Deutschland'),
       ('DE', 'it', 'Germania'),

       -- Spain
       ('ES', 'en', 'Spain'),
       ('ES', 'es', 'España'),
       ('ES', 'pt', 'Espanha'),
       ('ES', 'fr', 'Espagne'),
       ('ES', 'de', 'Spanien'),
       ('ES', 'it', 'Spagna'),

       -- France
       ('FR', 'en', 'France'),
       ('FR', 'es', 'Francia'),
       ('FR', 'pt', 'França'),
       ('FR', 'fr', 'France'),
       ('FR', 'de', 'Frankreich'),
       ('FR', 'it', 'Francia'),

       -- United Kingdom
       ('GB', 'en', 'United Kingdom'),
       ('GB', 'es', 'Reino Unido'),
       ('GB', 'pt', 'Reino Unido'),
       ('GB', 'fr', 'Royaume-Uni'),
       ('GB', 'de', 'Vereinigtes Königreich'),
       ('GB', 'it', 'Regno Unito'),

       -- Italy
       ('IT', 'en', 'Italy'),
       ('IT', 'es', 'Italia'),
       ('IT', 'pt', 'Itália'),
       ('IT', 'fr', 'Italie'),
       ('IT', 'de', 'Italien'),
       ('IT', 'it', 'Italia'),

       -- Portugal
       ('PT', 'en', 'Portugal'),
       ('PT', 'es', 'Portugal'),
       ('PT', 'pt', 'Portugal'),
       ('PT', 'fr', 'Portugal'),
       ('PT', 'de', 'Portugal'),
       ('PT', 'it', 'Portogallo');
