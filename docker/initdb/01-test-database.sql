-- Runs only when the container starts with an empty volume. On an existing one, create it by hand
-- (see README). The tests use this database so they never touch the data in lfae
CREATE DATABASE lfae_test OWNER lfae_admin;
