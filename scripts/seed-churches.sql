-- =============================================================================
--   THE CHURCHES OF TODAY'S WEBSITE (see "Example churches" in README.md)
-- =============================================================================
-- Copied from LFAE.Client's church.service.ts, with the same slugs: they are the public URLs.
-- Not a Flyway migration: the tests expect empty tables, and each database chooses to run it.
--
-- It only adds. A church whose slug is already there, also in the trash, is left as it is, so running
-- it again is safe. It is a single statement: either everything is added or nothing is.
--
-- Not here, to add in the dashboard: contacts (they need a consent) and photos (they are files).
WITH seed (slug, type, country_code, city, name, address, latitude, longitude, service_time) AS (
    -- city: in its own language. Without an address, the position is only the city's centre
    VALUES
        ('madrid', 'church', 'ES', 'Madrid', 'Church in Madrid',
         'Calle de los Algodonales 40, Madrid', 40.461296, -3.702508, TIME '11:00'),
        ('barcelona', 'church', 'ES', 'Barcelona', 'Church in Barcelona',
         'Carrer de Nàpols, 337, Barcelona', 41.404924, 2.166615, '10:00'),
        ('valencia', 'church', 'ES', 'Valencia', 'Church in Valencia',
         'C. Lepanto, 9, Xirivella (Valencia)', 39.464596, -0.436260, '11:00'),
        ('gijon', 'church', 'ES', 'Gijón', 'Church in Gijón',
         NULL, 43.5322, -5.6611, '10:00'),
        ('solares', 'church', 'ES', 'Solares', 'Church in Solares',
         NULL, 43.3857, -3.7375, '10:00'),
        ('castro-urdiales', 'church', 'ES', 'Castro Urdiales', 'Church in Castro Urdiales',
         NULL, 43.3846, -3.2153, '10:00'),
        ('lisbon', 'church', 'PT', 'Lisboa', 'Church in Lisbon',
         'Rua Cruz da Carreira, 4B, 1150-119 Lisboa', 38.724395, -9.140555, '10:00'),
        ('porto', 'church', 'PT', 'Porto', 'Church in Porto',
         'Rua Antero de Quental 1046, Porto', 41.167453, -8.610805, '10:00'),
        ('braga', 'church', 'PT', 'Braga', 'Church in Braga',
         'Calçada de Santa Tecla, 29, São Victor, Braga', 41.5464, -8.4087, '10:00'),
        ('aveiro', 'church', 'PT', 'Aveiro', 'Church in Aveiro',
         'Rua de Sá, 62, Aveiro', 40.646194, -8.644376, '10:00'),
        ('torres-vedras', 'mission_center', 'PT', 'Torres Vedras', 'CODE – Torres Vedras',
         'Rua Simão 20, 2560-044 A dos Cunhados, Torres Vedras', 39.13016, -9.319465, '10:30'),
        ('kleinglattbach', 'church', 'DE', 'Kleinglattbach', 'Church in Kleinglattbach',
         'Adenauerstraße 16, 71665 Kleinglattbach', 48.953545, 8.983454, '10:15'),
        ('modena', 'church', 'IT', 'Modena', 'Church in Modena',
         NULL, 44.6471, 10.9252, '10:00'),
        ('milan', 'church', 'IT', 'Milano', 'Church in Milan',
         NULL, 45.4642, 9.19, '10:00'),
        ('rome', 'church', 'IT', 'Roma', 'Church in Rome',
         NULL, 41.9028, 12.4964, '10:00')
),
-- Only what differs from the rest: the city in English, and the one text about a church
english (slug, city, description) AS (
    VALUES
        ('lisbon', 'Lisbon', NULL),
        ('milan', 'Milan', NULL),
        ('rome', 'Rome', NULL),
        ('torres-vedras', NULL,
         'CODE (Centro da Obra de Deus na Europa) is also the home of CEAPE, our missionary training centre.')
),
-- created_by stays empty: nobody typed them in the dashboard
added AS (
    INSERT INTO churches (type, slug, country_code, city, address, latitude, longitude, created_at, updated_at)
    SELECT type, slug, country_code, city, address, latitude, longitude, now(), now()
    FROM seed
    ON CONFLICT (slug) DO NOTHING
    RETURNING id, slug
),
texts AS (
    INSERT INTO church_translations (church_id, language_code, name, city, description)
    SELECT added.id, 'en', seed.name, english.city, english.description
    FROM added
    JOIN seed USING (slug)
    LEFT JOIN english USING (slug)
),
-- The website calls them "Services". The type is created only if it is needed and isn't there
existing_type AS (
    SELECT meeting_type_id AS id
    FROM meeting_type_translations
    WHERE language_code = 'en' AND LOWER(TRIM(name)) = 'service'
),
new_type AS (
    INSERT INTO meeting_types (id)
    SELECT gen_random_uuid()
    WHERE NOT EXISTS (SELECT FROM existing_type) AND EXISTS (SELECT FROM added)
    RETURNING id
),
new_type_name AS (
    INSERT INTO meeting_type_translations (meeting_type_id, language_code, name)
    SELECT id, 'en', 'Service' FROM new_type
)
INSERT INTO church_meetings (church_id, meeting_type_id, weekday, start_time)
SELECT added.id, service.id, 7, seed.service_time -- 7: Sunday
FROM added
JOIN seed USING (slug)
CROSS JOIN (SELECT id FROM existing_type UNION ALL SELECT id FROM new_type) service;
