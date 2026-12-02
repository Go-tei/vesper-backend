-- Ejecutar como vesper_migrator después de aplicar Flyway y antes de desplegar.
BEGIN;
REVOKE ALL ON vesper.flyway_schema_history FROM vesper_app;
REVOKE INSERT, UPDATE, DELETE ON vesper.roles FROM vesper_app;
REVOKE ALL ON ALL TABLES IN SCHEMA vesper FROM PUBLIC, anon, authenticated;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA vesper FROM PUBLIC, anon, authenticated;
COMMIT;
