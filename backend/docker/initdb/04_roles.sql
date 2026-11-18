-- Database logins. Change the passwords; in production use your host's secret store.
-- web_app:  what the website connects as. Reads the catalogue, reads/writes the app schema.
-- pipeline: what the data pipeline connects as. Owns the catalogue reload; no access to user data.
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'web_app')  THEN CREATE ROLE web_app  LOGIN PASSWORD 'change-me'; END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'pipeline') THEN CREATE ROLE pipeline LOGIN PASSWORD 'change-me'; END IF;
END $$;

GRANT USAGE ON SCHEMA catalogue TO web_app, pipeline;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogue TO web_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA catalogue TO pipeline;

GRANT USAGE ON SCHEMA app TO web_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA app TO web_app;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA app TO web_app;
REVOKE UPDATE, DELETE ON app.admin_audit_log FROM web_app;   -- the audit log is append-only
-- ...except for blanking a deleted account's personal details, which only this function can do (02_app_schema.sql)
REVOKE EXECUTE ON FUNCTION app.erase_audit_details(bigint) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION app.erase_audit_details(bigint) TO web_app;
REVOKE ALL ON SCHEMA app FROM pipeline;
