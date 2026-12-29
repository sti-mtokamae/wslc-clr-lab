[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$ProjectRoot,
    [Parameter(Mandatory)][ValidateSet('backend', 'frontend')][string]$Target,
    [switch]$ReportStatus
)

$ErrorActionPreference = 'Stop'
$stage = 'project-root'
$evidence = [ordered]@{}

function Write-ListenerStatus([string]$State, [string]$Reason, [string]$Detail, $Listener) {
    $response = [ordered]@{
        state = $State
        reason = $Reason
        detail = $Detail
        checkedAt = [DateTime]::UtcNow.ToString('o')
        evidence = $evidence
    }
    if ($Listener) {
        foreach ($key in $Listener.Keys) { $response[$key] = $Listener[$key] }
    }
    $response | ConvertTo-Json -Depth 5 -Compress
}

trap {
    if ($ReportStatus) {
        $reason = if ($_.Exception -is [UnauthorizedAccessException] -or
            $_.CategoryInfo.Category -eq 'PermissionDenied') { 'access-denied' } else { $stage }
        $evidence.stage = $stage
        Write-ListenerStatus 'unknown' $reason $_.Exception.Message
        exit 0
    }
    [Console]::Error.WriteLine($_.Exception.Message)
    exit 1
}

$repository = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$app = Join-Path $repository 'app-projects/clr-star-bridge'
$expectedRoot = if ($Target -eq 'backend') { $app } else { Join-Path $app 'browser' }
if (-not $IsWindows -or [IO.Path]::GetFullPath($ProjectRoot) -ne $expectedRoot) {
    throw 'Cannot verify this CLR Star Bridge project root with the Windows listener check.'
}
$evidence.projectRoot = $expectedRoot
if ($ReportStatus -and $Target -ne 'backend') {
    throw 'Structured status is available for the CLR Star Bridge backend.'
}

function Read-PositiveIntegerFile([string]$File, [int]$Maximum) {
    if (-not (Test-Path -LiteralPath $File -PathType Leaf)) {
        throw "Missing listener metadata: $File"
    }
    $raw = ([string](Get-Content -LiteralPath $File -Raw)).Trim()
    $number = 0
    if ($raw -notmatch '^[0-9]+$' -or -not [int]::TryParse($raw, [ref]$number) -or
        $number -lt 1 -or $number -gt $Maximum) {
        throw "Invalid listener metadata: $File"
    }
    $number
}

function Get-HostLockState([string]$File) {
    try {
        $stream = [IO.File]::Open($File, 'Open', 'Read', 'ReadWrite')
    } catch [IO.IOException] {
        # Only Windows sharing/lock violations indicate a held lock.
        if (($_.Exception.HResult -band 0xffff) -in 32, 33) { return 'held' }
        throw
    }
    $stream.Dispose()
    return 'idle'
}

function Test-PortMetadataAbsent([string]$File) {
    try {
        $null = [IO.File]::GetAttributes($File)
        return $false
    } catch [IO.FileNotFoundException] {
        return $true
    }
}

$address = '127.0.0.1'
$portFile = if ($Target -eq 'backend') {
    Join-Path $ProjectRoot '.nrepl-port'
} else {
    Join-Path $ProjectRoot '.local/shadow-cache/nrepl.port'
}
$lockFile = Join-Path $ProjectRoot '.local/nrepl-host.lock'
if ($ReportStatus) {
    $stage = 'host-lock'
    $evidence.hostLock = Get-HostLockState $lockFile
    if ($evidence.hostLock -eq 'idle') {
        $stage = 'idle-lock-with-port-metadata'
        if (-not (Test-PortMetadataAbsent $portFile)) {
            throw 'The idle host lock and existing port metadata do not establish a stopped host.'
        }
        $evidence.portFile = 'absent'
        $stage = 'host-lock-changed'
        if ((Get-HostLockState $lockFile) -ne 'idle') {
            throw 'The host acquired its lock during the check.'
        }
        Write-ListenerStatus 'stopped' 'idle-host-lock' 'The existing app-specific lock was idle and the port file was absent.'
        exit 0
    }
}
$stage = 'port-metadata'
$port = Read-PositiveIntegerFile $portFile 65535
$evidence.portFile = $portFile
$evidence.recordedPort = $port
$writtenAt = (Get-Item -LiteralPath $portFile).LastWriteTimeUtc
$stage = 'listener-query'
$table = & (Join-Path $env:SystemRoot 'System32/netstat.exe') -ano -p tcp
if ($LASTEXITCODE -ne 0) { throw 'Could not read the IPv4 TCP listener table.' }
$endpoint = [regex]::Escape("${address}:$port")
$owners = @(
    foreach ($row in $table) {
        if ($row -match "^\s*TCP\s+$endpoint\s+\S+\s+LISTENING\s+(\d+)\s*$") {
            [int]$Matches[1]
        }
    }
)
$evidence.listenerCount = $owners.Count
if ($owners.Count -ne 1) {
    $stage = if ($owners.Count -eq 0) { 'listener-not-found' } else { 'multiple-listeners' }
    throw "Expected one live loopback listener at ${address}:$port; found $($owners.Count)."
}
$stage = 'listener-process'
$process = Get-Process -Id $owners[0]
$evidence.listenerPid = $process.Id
if ($process.StartTime.ToUniversalTime() -gt $writtenAt) {
    $stage = 'stale-port-metadata'
    throw "The nREPL port file predates listener PID $($process.Id)."
}

if ($Target -eq 'backend') {
    $expectedExe = Join-Path $repository '.dotnet/dotnet.exe'
    $stage = 'host-lock'
    $evidence.hostLock = Get-HostLockState $lockFile
    if ($evidence.hostLock -ne 'held') {
        throw "The CLR Star Bridge host lock is idle: $lockFile"
    }
} else {
    $pidFile = Join-Path $ProjectRoot '.local/shadow-cache/server.pid'
    if ((Read-PositiveIntegerFile $pidFile ([int]::MaxValue)) -ne $process.Id) {
        throw "The shadow-cljs PID file does not match listener PID $($process.Id)."
    }
    . (Join-Path $repository 'scripts/java-runtime.ps1')
    $expectedExe = (Get-LabJavaSettings $repository).Exe
}
$stage = 'listener-owner'
if (-not $process.Path -or $process.Path -ne $expectedExe) {
    throw "Listener PID $($process.Id) does not use the expected executable: $expectedExe"
}
$evidence.executable = $expectedExe
$stage = 'listener-changed'
if ($process.HasExited -or (Read-PositiveIntegerFile $portFile 65535) -ne $port -or
    (Get-Item -LiteralPath $portFile).LastWriteTimeUtc -ne $writtenAt) {
    throw 'The listener metadata changed while being checked. Select the target again.'
}

if ($ReportStatus) {
    $stage = 'host-lock-changed'
    if ((Get-HostLockState $lockFile) -ne 'held') {
        throw 'The host released its lock during the check.'
    }
    Write-ListenerStatus 'ready' 'verified-loopback-listener' 'Port metadata, loopback listener, executable and host lock matched.' @{
        host = $address; port = $port; pid = $process.Id
    }
    exit 0
}

[pscustomobject]@{ host = $address; port = $port; pid = $process.Id } | ConvertTo-Json -Compress
