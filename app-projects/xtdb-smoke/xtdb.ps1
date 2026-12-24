[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateSet('Start', 'Status', 'Wait', 'Logs', 'Stop')][string]$Action,
    [Parameter(Mandatory)][ValidatePattern('^[a-zA-Z0-9][a-zA-Z0-9_.-]+$')][string]$Session,
    [Parameter(Mandatory)][ValidatePattern('^[a-zA-Z0-9][a-zA-Z0-9_.-]+$')][string]$Name,
    [Parameter(Mandatory)][guid]$Owner,
    [ValidateRange(1024, 65535)][int]$SqlPort = 15432,
    [ValidateRange(1024, 65535)][int]$HealthPort = 18081,
    [string]$DataDirectory,
    [string]$LogPath
)

$ErrorActionPreference = 'Stop'
$scripts = Join-Path $PSScriptRoot '../../scripts'
$image = 'ghcr.io/xtdb/xtdb:2.2.1'
$imageId = 'sha256:3d1cfba3f68562a1d1f55e61615eda42c9309071fd1d5394286b95f625e8e479'
$ownerLabel = 'io.wslc-clr-lab.xtdb.owner'
$configLabel = 'io.wslc-clr-lab.xtdb.configuration'
if ($Owner -eq [guid]::Empty -or $SqlPort -eq $HealthPort) { throw 'Use a nonempty owner GUID and distinct ports.' }

function Invoke-Wslc([string[]]$Arguments, [int]$TimeoutMs = 15000) {
    $result = & (Join-Path $scripts 'invoke-host-process.ps1') -Executable wslc.exe `
        -ArgumentList (@('--session', $Session) + $Arguments) -TimeoutMs $TimeoutMs
    if ($result.TimedOut) { throw "WSLc $($Arguments[0]) timed out ($TimeoutMs ms)." }
    if ($result.ExitCode -ne 0) { throw "WSLc $($Arguments[0]) exited $($result.ExitCode): $($result.StandardError.Trim())" }
    if ($Arguments[0] -eq 'logs') { return $result.StandardOutput + $result.StandardError }
    $result.StandardOutput
}

function Get-OwnedContainer {
    $listing = (Invoke-Wslc @('list', '--all', '--no-trunc', '--format', 'json')).Trim()
    $containers = if ($listing.StartsWith('[')) {
        $listing | ConvertFrom-Json
    } elseif ($listing) {
        $listing -split '\r?\n' | ConvertFrom-Json
    }
    $matchesByName = @($containers | Where-Object { $Name -cin @($_.Names) })
    if ($matchesByName.Count -eq 0) { return }
    if ($matchesByName.Count -ne 1) { throw "Ambiguous container name: $Name." }
    $candidate = $matchesByName[0]
    $metadata = Invoke-Wslc @('inspect', '--type', 'container', $candidate.ID) | ConvertFrom-Json
    if ($metadata.Config.Labels.$ownerLabel -cne $Owner.ToString() -or $metadata.Image -cne $imageId) {
        throw "Container $Name already exists. Owner or image does not match."
    }
    # WSLc 3.0.5 exposes configured publications here even before the ports are listening.
    $publication = [regex]::Match($candidate.Labels,
        '(?:^|,)com\.microsoft\.wsl\.container\.metadata=(\{.*?\})(?=,[a-zA-Z0-9_.-]+=|$)')
    if ($publication.Success) {
        $published = $publication.Groups[1].Value | ConvertFrom-Json
        $metadata | Add-Member -NotePropertyName WslcPublications -NotePropertyValue $published.V1.Ports
    }
    $metadata
}

function Assert-LoopbackBindings($Container) {
    $bindings = @($Container.WslcPublications)
    $expected = @{ 5432 = $SqlPort; 8080 = $HealthPort }
    if ($bindings.Count -ne $expected.Count) {
        throw 'The container must publish exactly the SQL and health ports.'
    }
    foreach ($port in $expected.Keys) {
        $entries = @($bindings | Where-Object ContainerPort -EQ $port)
        if ($entries.Count -ne 1 -or $entries[0].BindingAddress -cne '127.0.0.1' -or
            $entries[0].HostPort -ne $expected[$port] -or $entries[0].Protocol -ne 6) {
            throw "Unexpected binding for $port. Check the recorded loopback port arguments."
        }
    }
}

$container = Get-OwnedContainer
if ($Action -eq 'Start') {
    $mount = @()
    if ($DataDirectory) {
        if (-not [IO.Path]::IsPathFullyQualified($DataDirectory)) { throw 'Pass an absolute data directory.' }
        $directory = Get-Item -LiteralPath $DataDirectory
        if (-not $directory.PSIsContainer -or $directory.FullName -match ',') { throw 'Pass an existing data directory without commas.' }
        $mount = @('--mount', "type=bind,source=$($directory.FullName),target=/var/lib/xtdb")
    }
    $config = (@($SqlPort, $HealthPort) + $mount) -join '|'
    $configHash = [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($config)))
    if (-not $container) {
        # Resolve and verify the versioned image before creating anything. Pull is a separate operation.
        $localImage = Invoke-Wslc @('image', 'inspect', $image) | ConvertFrom-Json
        if ($localImage.Id -cne $imageId) { throw "Unexpected image ID for $image." }
        $create = @('create', '--pull', 'never', '--name', $Name, '--label', "$ownerLabel=$Owner",
            '--label', "$configLabel=$configHash", '--cpus', '2', '--memory', '3G',
            '--env', 'JAVA_TOOL_OPTIONS=-Xmx1g -XX:MaxDirectMemorySize=1g',
            '--publish', "127.0.0.1:${SqlPort}:5432", '--publish', "127.0.0.1:${HealthPort}:8080")
        Invoke-Wslc ($create + $mount + $image) | Out-Null
        $container = Get-OwnedContainer
    }
    if (-not $container -or $container.Config.Labels.$configLabel -cne $configHash) {
        throw 'Container configuration differs. Inspect it and choose a new name for a different configuration.'
    }
    Assert-LoopbackBindings $container
    if (-not $container.State.Running) {
        Invoke-Wslc @('start', $container.Id) | Out-Null
        $container = Get-OwnedContainer
        if (-not $container.State.Running) { throw 'The dedicated container did not stay running. Use Logs for diagnosis.' }
    }
}
if (-not $container) { throw "Container not found in the selected session: $Name." }

switch ($Action) {
    'Wait' {
        Assert-LoopbackBindings $container
        if (-not $container.State.Running) { throw 'The dedicated container is not running.' }
        $ready = & (Join-Path $scripts 'invoke-readiness.ps1') -Url "http://127.0.0.1:$HealthPort/healthz/started" `
            -ExpectedStatuses 200 -TimeoutMs 60000 -IntervalMs 500 -ProbeTimeoutMs 1500
        if (-not $ready.Ok) { throw "XTDB health check $($ready.Status): $($ready.Reason), $($ready.Attempts) attempts." }
        [pscustomobject]@{ Stage = 'xtdb-started'; HttpStatus = $ready.LastCheck.StatusCode; Attempts = $ready.Attempts }
    }
    'Logs' {
        $logs = Invoke-Wslc @('logs', '--tail', '100', $container.Id)
        if ($LogPath) {
            $path = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($LogPath)
            $file = [IO.File]::Open($path, [IO.FileMode]::CreateNew)
            try {
                $bytes = [Text.Encoding]::UTF8.GetBytes($logs)
                $file.Write($bytes, 0, $bytes.Length)
            } finally { $file.Dispose() }
        } else { $logs }
    }
    'Stop' {
        if ($container.State.Running) { Invoke-Wslc @('stop', $container.Id) | Out-Null }
        $container = Get-OwnedContainer
        if (-not $container -or $container.State.Running) { throw 'Could not confirm the dedicated container stopped.' }
        [pscustomobject]@{ Stage = 'container'; Id = $container.Id; Running = $false; State = $container.State.Status }
    }
    default {
        Assert-LoopbackBindings $container
        [pscustomobject]@{ Stage = 'container'; Id = $container.Id; Image = $container.Config.Image
            Running = $container.State.Running; State = $container.State.Status
            SqlPort = $SqlPort; HealthPort = $HealthPort; Mounts = $container.Mounts
            MemoryBytes = $container.HostConfig.Memory; NanoCpus = $container.HostConfig.NanoCpus }
    }
}
