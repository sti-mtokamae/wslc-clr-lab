[CmdletBinding()]
param([ValidatePattern('^[A-Za-z0-9][A-Za-z0-9_-]{0,79}$')]
      [string]$Name = ('db-' + (Get-Date -Format 'yyyyMMdd-HHmmss')))
$ErrorActionPreference = 'Stop'
$project = Split-Path $PSScriptRoot -Parent
$db = Join-Path $PSScriptRoot 'db.ps1'
$destination = Join-Path $project ".local/investigation/$Name.json"
if (Test-Path -LiteralPath $destination) { throw 'Snapshot already exists; choose another -Name.' }
function Read-JsonQuery([string]$Sql) {
    $lines = @(& $db sql -Database 'Implem.Pleasanter' -Sql $Sql)
    (($lines | Where-Object { $_ -notin @('BEGIN', 'ROLLBACK') }) -join [Environment]::NewLine) | ConvertFrom-Json
}
$wasRunning = (& $db status).State -eq 'running'
try {
    & $db start | Out-Host
    $inventory = Read-JsonQuery (Get-Content -LiteralPath (Join-Path $project 'notebooks/db-inventory.sql') -Raw)
    $queries = @(foreach ($table in $inventory.tables) {
        $literal = $table.Replace("'", "''")
        $identifier = $table.Replace('"', '""')
        "SELECT '$literal' AS table_name, count(*) AS rows FROM `"Implem.Pleasanter`".`"$identifier`""
    })
    $allCounts = Read-JsonQuery ('BEGIN TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY; ' +
        'SELECT jsonb_object_agg(table_name, rows) FROM (' + ($queries -join ' UNION ALL ') + ') counts; ROLLBACK;')
    $inventory | Add-Member -NotePropertyName all_table_counts -NotePropertyValue $allCounts
    New-Item -ItemType Directory -Path (Split-Path $destination) -Force | Out-Null
    $inventory | ConvertTo-Json -Depth 100 | Set-Content -LiteralPath $destination -Encoding utf8
    [pscustomobject]@{ Snapshot=$destination; TableCount=$inventory.tables.Count; Counts=$inventory.counts }
} finally {
    if (-not $wasRunning) { & $db stop | Out-Host }
}
