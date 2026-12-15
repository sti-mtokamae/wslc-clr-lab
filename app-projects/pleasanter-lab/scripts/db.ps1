[CmdletBinding()]
param(
    [Parameter(Position = 0)]
    [ValidateSet('start', 'status', 'stop', 'discard', 'sql')]
    [string]$Action = 'status',
    [string]$Sql,
    [string]$Database = 'postgres'
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$projectRoot = Split-Path $PSScriptRoot -Parent
# Keep the existing repository ownership label when relocating the support code.
$labRoot = [IO.Path]::GetFullPath((Join-Path $projectRoot '../..'))
$localRoot = Join-Path $projectRoot '.local/db'
$configFile = Join-Path $localRoot 'connection.json'
$envFile = Join-Path $localRoot 'postgres.env'
$containerName = 'wslc-clr-lab-pleasanter-db'
$volumeName = 'wslc-clr-lab-pleasanter-db-data'
$labelKey = 'wslc-clr-lab.pleasanter-db'
$hostPort = 25432

function Invoke-Wslc {
    param([string[]]$Arguments)
    $output = & wslc @Arguments
    if ($LASTEXITCODE -ne 0) { throw "WSLc $($Arguments[0]) failed ($LASTEXITCODE)." }
    $output
}

function Read-Resource {
    param([string]$Kind, [string]$Name)
    $arguments = if ($Kind -eq 'volume') { @('volume', 'inspect', $Name) }
                 else { @('inspect', '--type', 'container', $Name) }
    $output = & wslc @arguments 2>$null
    if ($LASTEXITCODE -eq 0) { @($output | ConvertFrom-Json)[0] }
    elseif (($output -join "`n").Trim() -ne '[]') {
        throw "Cannot inspect $Kind '$Name'; refusing to assume it is missing."
    }
}

function Assert-Owned {
    param($Resource, [string]$Kind)
    if ($null -eq $Resource) { return }
    $labels = if ($Kind -eq 'container') { $Resource.Config.Labels } else { $Resource.Labels }
    if ($null -eq $labels -or $labels.$labelKey -ne $labRoot) {
        throw "Refusing to change $Kind without this lab's ownership label."
    }
}

function Stop-Db {
    param($Container)
    if ($null -ne $Container -and $Container.State.Running) {
        Invoke-Wslc -Arguments @('stop', $containerName)
    }
}

# Serialize operations from different shells; keep lock outside the data directory.
New-Item -ItemType Directory -Path (Join-Path $projectRoot '.local') -Force | Out-Null
$guard = [IO.FileStream]::new((Join-Path $projectRoot '.local/db.lock'),
    [IO.FileMode]::OpenOrCreate, [IO.FileAccess]::ReadWrite, [IO.FileShare]::None)
try {
    $container = Read-Resource 'container' $containerName
    $volume = Read-Resource 'volume' $volumeName
    Assert-Owned $container 'container'
    Assert-Owned $volume 'volume'

    switch ($Action) {
        'status' {
            [pscustomobject]@{
                Container = $containerName
                State = if ($container) { $container.State.Status } else { 'not-created' }
                Volume = $volumeName
                VolumeExists = $null -ne $volume
                Endpoint = "127.0.0.1:$hostPort"
                CredentialsFile = $configFile
            }
        }
        'start' {
            if (-not (Test-Path -LiteralPath $configFile)) {
                if ($container -or $volume) { throw 'Credentials missing for an existing DB; restore them or discard explicitly.' }
                New-Item -ItemType Directory -Path $localRoot -Force | Out-Null
                $config = [ordered]@{
                    host = '127.0.0.1'; port = $hostPort; database = 'postgres'; user = 'postgres'
                    password = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
                }
                $config | ConvertTo-Json | Set-Content -LiteralPath $configFile -Encoding utf8
            }
            $config = Get-Content -LiteralPath $configFile -Raw | ConvertFrom-Json
            if (-not $volume) {
                Invoke-Wslc -Arguments @('volume', 'create', '--label', "${labelKey}=$labRoot", $volumeName)
            }
            if ($container) {
                if (-not $container.State.Running) { Invoke-Wslc -Arguments @('start', $containerName) }
            } else {
                @("POSTGRES_USER=$($config.user)", "POSTGRES_DB=$($config.database)",
                  "POSTGRES_PASSWORD=$($config.password)", "PGPASSWORD=$($config.password)") |
                    Set-Content -LiteralPath $envFile -Encoding utf8NoBOM
                Invoke-Wslc -Arguments @('run', '--detach', '--name', $containerName,
                    '--label', "${labelKey}=$labRoot", '--env-file', $envFile,
                    '--mount', "type=volume,source=$volumeName,target=/var/lib/postgresql/data",
                    '--publish', "127.0.0.1:${hostPort}:5432", 'postgres:16')
            }
            $deadline = [DateTime]::UtcNow.AddSeconds(120)
            do {
                & wslc exec $containerName pg_isready -h 127.0.0.1 -U postgres -d postgres *> $null
                if ($LASTEXITCODE -eq 0) { break }
                if ([DateTime]::UtcNow -ge $deadline) {
                    Invoke-Wslc -Arguments @('logs', '--tail', '30', $containerName)
                    throw 'PostgreSQL readiness timed out.'
                }
                Start-Sleep -Seconds 1
            } while ($true)
            Invoke-Wslc -Arguments @('exec', $containerName, 'psql', '-X', '-h', '127.0.0.1',
                '-U', 'postgres', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-At', '-c', 'SELECT 1')
            Write-Host "PostgreSQL ready at 127.0.0.1:$hostPort"
        }
        'stop' { Stop-Db $container }
        'sql' {
            if (-not $container -or -not $container.State.Running) { throw 'Start the DB first.' }
            if ([string]::IsNullOrWhiteSpace($Sql)) { throw '-Sql is required.' }
            Invoke-Wslc -Arguments @('exec', $containerName, 'psql', '-X', '-h', '127.0.0.1',
                '-U', 'postgres', '-d', $Database, '-v', 'ON_ERROR_STOP=1', '-At', '-c', $Sql)
        }
        'discard' {
            Stop-Db $container
            if ($container) { Invoke-Wslc -Arguments @('remove', $containerName) }
            if ($volume) { Invoke-Wslc -Arguments @('volume', 'remove', $volumeName) }
            $expected = [IO.Path]::GetFullPath((Join-Path $projectRoot '.local/db'))
            if ([IO.Path]::GetFullPath($localRoot) -ne $expected) { throw 'Unexpected credentials directory.' }
            if (Test-Path -LiteralPath $localRoot) {
                if ((Get-Item -LiteralPath $localRoot).Attributes -band [IO.FileAttributes]::ReparsePoint) {
                    throw 'Refusing to delete a redirected directory.'
                }
                Remove-Item -LiteralPath $localRoot -Recurse -Force
            }
            Write-Host 'Discarded this experiment container, DB volume, and credentials.'
        }
    }
} finally { $guard.Dispose() }
