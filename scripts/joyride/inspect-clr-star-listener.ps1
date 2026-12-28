[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$ProjectRoot,
    [Parameter(Mandatory)][ValidateSet('backend', 'frontend')][string]$Target
)

$ErrorActionPreference = 'Stop'
trap {
    [Console]::Error.WriteLine($_.Exception.Message)
    exit 1
}

$repository = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$app = Join-Path $repository 'app-projects/clr-star-bridge'
$expectedRoot = if ($Target -eq 'backend') { $app } else { Join-Path $app 'browser' }
if (-not $IsWindows -or [IO.Path]::GetFullPath($ProjectRoot) -ne $expectedRoot) {
    throw 'Cannot verify this CLR Star Bridge project root with the Windows listener check.'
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

function Assert-HostLock([string]$File) {
    try {
        $stream = [IO.File]::Open($File, 'Open', 'Read', 'ReadWrite')
    } catch [IO.IOException] {
        # Only Windows sharing/lock violations indicate a held lock.
        if (($_.Exception.HResult -band 0xffff) -in 32, 33) { return }
        throw
    }
    $stream.Dispose()
    throw "The CLR Star Bridge host lock is idle: $File"
}

$address = '127.0.0.1'
$portFile = if ($Target -eq 'backend') {
    Join-Path $ProjectRoot '.nrepl-port'
} else {
    Join-Path $ProjectRoot '.local/shadow-cache/nrepl.port'
}
$port = Read-PositiveIntegerFile $portFile 65535
$writtenAt = (Get-Item -LiteralPath $portFile).LastWriteTimeUtc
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
if ($owners.Count -ne 1) {
    throw "Expected one live loopback listener at ${address}:$port; found $($owners.Count)."
}
$process = Get-Process -Id $owners[0]
if ($process.StartTime.ToUniversalTime() -gt $writtenAt) {
    throw "The nREPL port file predates listener PID $($process.Id)."
}

if ($Target -eq 'backend') {
    $expectedExe = Join-Path $repository '.dotnet/dotnet.exe'
    Assert-HostLock (Join-Path $ProjectRoot '.local/nrepl-host.lock')
} else {
    $pidFile = Join-Path $ProjectRoot '.local/shadow-cache/server.pid'
    if ((Read-PositiveIntegerFile $pidFile ([int]::MaxValue)) -ne $process.Id) {
        throw "The shadow-cljs PID file does not match listener PID $($process.Id)."
    }
    . (Join-Path $repository 'scripts/java-runtime.ps1')
    $expectedExe = (Get-LabJavaSettings $repository).Exe
}
if (-not $process.Path -or $process.Path -ne $expectedExe) {
    throw "Listener PID $($process.Id) does not use the expected executable: $expectedExe"
}
if ($process.HasExited -or (Read-PositiveIntegerFile $portFile 65535) -ne $port -or
    (Get-Item -LiteralPath $portFile).LastWriteTimeUtc -ne $writtenAt) {
    throw 'The listener metadata changed while being checked. Select the target again.'
}

[pscustomobject]@{ host = $address; port = $port; pid = $process.Id } | ConvertTo-Json -Compress
