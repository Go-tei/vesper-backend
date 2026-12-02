-- Ejecutar una vez en el SQL Editor de un proyecto Supabase dedicado.
-- Configurar las contraseñas con psql \password en una sesión privada.
BEGIN;
CREATE ROLE vesper_migrator LOGIN NOINHERIT;
CREATE ROLE vesper_app LOGIN NOINHERIT;
GRANT vesper_migrator TO CURRENT_USER WITH INHERIT TRUE, SET TRUE;
CREATE SCHEMA vesper AUTHORIZATION vesper_migrator;
REVOKE ALL ON SCHEMA vesper FROM PUBLIC, anon, authenticated;
GRANT USAGE ON SCHEMA vesper TO vesper_app;
ALTER DEFAULT PRIVILEGES FOR ROLE vesper_migrator IN SCHEMA vesper
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO vesper_app;
ALTER DEFAULT PRIVILEGES FOR ROLE vesper_migrator IN SCHEMA vesper
    GRANT USAGE, SELECT ON SEQUENCES TO vesper_app;
REVOKE INHERIT OPTION FOR vesper_migrator FROM CURRENT_USER;
REVOKE SET OPTION FOR vesper_migrator FROM CURRENT_USER;
COMMIT;
