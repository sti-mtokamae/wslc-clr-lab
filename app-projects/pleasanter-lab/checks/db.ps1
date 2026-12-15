$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$dbScript = Join-Path $projectRoot 'scripts/db.ps1'

# This check is destructive, and is only for a fresh evaluation database.
try {
    & $dbScript start
    $dbCount = & $dbScript sql -Sql "SELECT count(*) FROM pg_database WHERE datname NOT IN ('postgres','template0','template1')"
    $tableCount = & $dbScript sql -Sql "SELECT count(*) FROM information_schema.tables WHERE table_schema NOT IN ('pg_catalog','information_schema')"
    if ([string]$dbCount -ne '0' -or [string]$tableCount -ne '0') {
        throw 'DB is not empty; refusing the destructive lifecycle check. Stop/discard explicitly if appropriate.'
    }
    & $dbScript sql -Sql 'SHOW server_version'
    & $dbScript sql -Sql "CREATE TABLE lab_lifecycle_probe(value text NOT NULL); INSERT INTO lab_lifecycle_probe VALUES ('retained');"
    & $dbScript stop
    & $dbScript start
    $value = & $dbScript sql -Sql 'SELECT value FROM lab_lifecycle_probe'
    if ([string]$value -ne 'retained') { throw 'DB data did not survive restart.' }
    Write-Host 'Restart preserved the row.'

    & $dbScript discard
    $status = & $dbScript status
    if ($status.State -ne 'not-created' -or $status.VolumeExists -or
        (Test-Path -LiteralPath $status.CredentialsFile)) {
        throw 'Discard left experiment resources behind.'
    }
    Write-Host 'Discard removed container, data volume, and credentials.'

    & $dbScript start
    $count = & $dbScript sql -Sql "SELECT count(*) FROM information_schema.tables WHERE table_name='lab_lifecycle_probe'"
    if ([string]$count -ne '0') { throw 'The recreated DB still has old data.' }
    Write-Host 'Fresh DB has no old table.'
} finally { & $dbScript stop }

Write-Host 'Pleasanter DB lifecycle OK; fresh DB is stopped.'
