-- Run with scripts/db.ps1 sql -Database 'Implem.Pleasanter' -Sql (Get-Content ... -Raw).
-- Save the result under .local/investigation/; site names/settings may be private.
BEGIN TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY;
SELECT jsonb_pretty(jsonb_build_object(
    'captured_at', CURRENT_TIMESTAMP,
    'database', current_database(),
    'server_version', current_setting('server_version'),
    'tables', (SELECT jsonb_agg(table_name ORDER BY table_name)
        FROM information_schema.tables
        WHERE table_schema = 'Implem.Pleasanter' AND table_type = 'BASE TABLE'),
    'columns', (SELECT jsonb_agg(jsonb_build_object(
        'table', table_name, 'column', column_name, 'type', data_type,
        'nullable', is_nullable) ORDER BY table_name, ordinal_position)
        FROM information_schema.columns
        WHERE table_schema = 'Implem.Pleasanter'
          AND table_name IN ('Sites', 'Items', 'Issues', 'Results', 'Tenants', 'Users', 'Extensions')),
    'counts', jsonb_build_object(
        'Sites', (SELECT count(*) FROM "Implem.Pleasanter"."Sites"),
        'Items', (SELECT count(*) FROM "Implem.Pleasanter"."Items"),
        'Issues', (SELECT count(*) FROM "Implem.Pleasanter"."Issues"),
        'Results', (SELECT count(*) FROM "Implem.Pleasanter"."Results"),
        'Tenants', (SELECT count(*) FROM "Implem.Pleasanter"."Tenants"),
        'Users', (SELECT count(*) FROM "Implem.Pleasanter"."Users"),
        'Extensions', (SELECT count(*) FROM "Implem.Pleasanter"."Extensions")),
    'sites', (SELECT COALESCE(jsonb_agg(jsonb_build_object(
        'site_id', "SiteId", 'title', "Title", 'reference_type', "ReferenceType",
        'parent_id', "ParentId", 'settings', NULLIF("SiteSettings", '')::jsonb)
        ORDER BY "SiteId"), '[]'::jsonb) FROM "Implem.Pleasanter"."Sites")
));
ROLLBACK;
