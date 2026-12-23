#requires -Version 7.4
using namespace System.Text.Json
using namespace System.Text.Json.Nodes

[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$RepositoryRoot,
    [Parameter(Mandatory)][string]$WorkspaceRoot,
    [string]$BackupDirectory,
    [switch]$Apply
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false

function Assert-UniqueKeys([JsonElement]$Element) {
    if ($Element.ValueKind -eq [JsonValueKind]::Object) {
        $keys = [Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
        foreach ($property in $Element.EnumerateObject()) {
            if (-not $keys.Add($property.Name)) { throw 'Duplicate JSON property; no settings written.' }
            Assert-UniqueKeys $property.Value
        }
    } elseif ($Element.ValueKind -eq [JsonValueKind]::Array) {
        foreach ($item in $Element.EnumerateArray()) { Assert-UniqueKeys $item }
    }
}

function Read-SettingsObject([string]$Text) {
    try { $document = [JsonDocument]::Parse($Text) }
    catch { throw 'Strict JSON required: JSONC comments, trailing commas, or malformed JSON are not supported. No settings written.' }
    try {
        if ($document.RootElement.ValueKind -ne [JsonValueKind]::Object) { throw 'Settings must be a JSON object.' }
        Assert-UniqueKeys $document.RootElement
    } finally { $document.Dispose() }
    return ,([JsonNode]::Parse($Text))
}

function Read-Utf8([byte[]]$Bytes) {
    $offset = if ($Bytes.Length -ge 3 -and $Bytes[0] -eq 239 -and $Bytes[1] -eq 187 -and $Bytes[2] -eq 191) { 3 } else { 0 }
    try { return [Text.UTF8Encoding]::new($false, $true).GetString($Bytes, $offset, $Bytes.Length - $offset) }
    catch { throw 'Settings must be valid UTF-8. No settings written.' }
}

function Resolve-Segments([string]$Base, [JsonNode]$Segments, [switch]$RepositoryRelative) {
    if ($Segments -isnot [JsonArray] -or $Segments.Count -eq 0) { throw 'projectRootPath/nReplPortFile must be a nonempty string array.' }
    $parts = @($Segments | ForEach-Object { $_.GetValue[string]() })
    if (@($parts | Where-Object { [string]::IsNullOrWhiteSpace($_) }).Count) { throw 'Empty path segment.' }
    if ($RepositoryRelative) {
        foreach ($part in $parts) {
            if ([IO.Path]::IsPathRooted($part) -or ($part -split '[/\\]') -contains '..') { throw 'Source paths must be repository-relative without parent traversal.' }
        }
    }
    $resolved = $Base
    foreach ($part in $parts) { $resolved = [IO.Path]::Combine($resolved, $part) }
    return [IO.Path]::GetFullPath($resolved)
}

function Canonical-Sequence([JsonNode]$Sequence, [string]$Base) {
    $copy = $Sequence.DeepClone()
    if ($copy['projectRootPath']) {
        $root = (Resolve-Segments $Base $copy['projectRootPath']).Replace('\', '/').TrimEnd('/')
        if ($IsWindows) { $root = $root.ToLowerInvariant() }
        $copy['projectRootPath'] = [JsonNode]::Parse((ConvertTo-Json -InputObject @($root) -Compress))
    }
    return ,$copy
}

$repository = (Resolve-Path -LiteralPath $RepositoryRoot).Path
$workspace = (Resolve-Path -LiteralPath $WorkspaceRoot).Path
if (-not (Test-Path -LiteralPath $repository -PathType Container) -or
    -not (Test-Path -LiteralPath $workspace -PathType Container)) { throw 'RepositoryRoot and WorkspaceRoot must be existing directories.' }
$sourcePath = Join-Path $repository '.vscode/calva-connect.json'
$settingsPath = Join-Path $workspace '.vscode/settings.json'
$source = Read-SettingsObject (Read-Utf8 ([IO.File]::ReadAllBytes($sourcePath)))
$key = 'calva.replConnectSequences'
if ($source.Count -ne 1 -or $source[$key] -isnot [JsonArray] -or $source[$key].Count -eq 0) { throw 'Source must contain only a nonempty calva.replConnectSequences array.' }
$exists = [IO.File]::Exists($settingsPath)
$originalBytes = if ($exists) { [IO.File]::ReadAllBytes($settingsPath) } else { [byte[]]::new(0) }
$settings = if ($exists) { Read-SettingsObject (Read-Utf8 $originalBytes) } else { ,([JsonObject]::new()) }
if ($settings.ContainsKey($key) -and $settings[$key] -isnot [JsonArray]) { throw 'Existing calva.replConnectSequences must be an array; no settings written.' }
if (-not $settings.ContainsKey($key)) { $settings[$key] = [JsonArray]::new() }
foreach ($existing in $settings[$key]) {
    if ($existing -isnot [JsonObject]) { throw 'Existing connection entries must be objects; no settings written.' }
}

$plan = [Collections.Generic.List[object]]::new()
$sourceNames = [Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
$sourceRoots = [Collections.Generic.HashSet[string]]::new($(if ($IsWindows) { [StringComparer]::OrdinalIgnoreCase } else { [StringComparer]::Ordinal }))
$allowed = @('name','projectType','projectRootPath','cljsType','nReplPortFile','selectedPortBehaviour','replSessionNames')
foreach ($entry in $source[$key]) {
    if ($entry -isnot [JsonObject]) { throw 'Source connection must be an object.' }
    foreach ($property in $entry) {
        if ($property.Key -cnotin $allowed) { throw 'Source contains unsupported properties. Launch, fallback, routing and automatic actions are not imported.' }
    }
    foreach ($required in $allowed) {
        if (-not $entry.ContainsKey($required) -or $null -eq $entry[$required]) { throw "Source requires property: $required." }
    }
    if ([string]::IsNullOrWhiteSpace($entry['name'].GetValue[string]()) -or
        $entry['projectType'].GetValue[string]() -cne 'generic' -or
        $entry['cljsType'].GetValue[string]() -cne 'none' -or
        $entry['selectedPortBehaviour'].GetValue[string]() -cne 'prompt') { throw 'Source requires a name, generic projectType, cljsType none and prompt port selection.' }
    if ($entry['replSessionNames'] -isnot [JsonObject] -or $entry['replSessionNames'].Count -ne 1 -or
        $entry['replSessionNames']['primary'].GetValue[string]() -notmatch '^[\p{L}\d_-]+$') { throw 'Source requires one valid primary session name.' }
    $project = Resolve-Segments $repository $entry['projectRootPath'] -RepositoryRelative
    if (-not $sourceNames.Add($entry['name'].ToString()) -or -not $sourceRoots.Add($project)) { throw 'Duplicate source name/project root; no settings written.' }
    if (-not (Test-Path -LiteralPath $project -PathType Container)) { throw 'Source project root does not exist.' }
    # Decline junction/symlink traversal rather than assigning another repository's root.
    $walk = $project
    while ($true) {
        if ((Get-Item -LiteralPath $walk -Force).Attributes -band [IO.FileAttributes]::ReparsePoint) { throw 'Project root through a symlink/junction is not supported.' }
        if ($walk -eq $repository) { break }
        $parent = Split-Path $walk -Parent
        if (-not $parent -or $parent -eq $walk) { throw 'Project root must stay inside RepositoryRoot.' }
        $walk = $parent
    }
    $null = Resolve-Segments $project $entry['nReplPortFile'] -RepositoryRelative
    $relative = [IO.Path]::GetRelativePath($workspace, $project).Replace('\','/')
    $segments = if ([IO.Path]::IsPathRooted($relative) -or $relative -eq '..' -or $relative.StartsWith('../')) {
        @($project.Replace('\','/'))
    } else { @($relative -split '/') }
    $candidate = $entry.DeepClone()
    $candidate['projectRootPath'] = [JsonNode]::Parse((ConvertTo-Json -InputObject @($segments) -Compress))
    $normalized = Canonical-Sequence $candidate $workspace
    $matches = @($settings[$key] | Where-Object {
        ($_.ContainsKey('name') -and $_['name'].ToString() -ceq $entry['name'].ToString()) -or
        ($_.ContainsKey('projectRootPath') -and
         [JsonNode]::DeepEquals((Canonical-Sequence $_ $workspace)['projectRootPath'], $normalized['projectRootPath']))
    })
    if ($matches.Count -gt 1) { throw "Ambiguous name/project root matches for '$($entry['name'])' at '$project'. Keep existing entries or edit them explicitly; no settings written." }
    $action = 'Add'
    if ($matches.Count -eq 1) {
        $existingNormalized = Canonical-Sequence $matches[0] $workspace
        if (-not [JsonNode]::DeepEquals($existingNormalized, $normalized)) {
            $fields = @(@($existingNormalized | ForEach-Object Key) + @($normalized | ForEach-Object Key) | Sort-Object -Unique | Where-Object {
                -not [JsonNode]::DeepEquals($existingNormalized[$_], $normalized[$_])
            })
            throw "Connection conflict for '$($entry['name'])' at '$project'; differing fields: $($fields -join ', '). Keep existing, or review/edit the source or local entry explicitly. No settings written."
        }
        $action = 'Reuse'
    } else { $settings[$key].Add($candidate) }
    $plan.Add([pscustomobject]@{Action=$action; Name=$entry['name'].ToString(); ProjectRoot=$project})
}
$changed = @($plan | Where-Object Action -eq 'Add').Count -gt 0
$backupPath = $null
if ($Apply -and $changed) {
    # Serialize and validate everything before touching the destination.
    $options = [JsonSerializerOptions]::new()
    $options.WriteIndented = $true
    $outputText = $settings.ToJsonString($options) + [Environment]::NewLine
    $null = Read-SettingsObject $outputText
    if ($exists) {
        if ([string]::IsNullOrWhiteSpace($BackupDirectory)) { throw 'Existing settings require an explicit Git-ignored BackupDirectory.' }
        $backupRoot = [IO.Path]::GetFullPath($BackupDirectory)
        $backupRelative = [IO.Path]::GetRelativePath($repository, $backupRoot)
        if ([IO.Path]::IsPathRooted($backupRelative) -or $backupRelative -eq '..' -or $backupRelative -match '^\.\.[/\\]') { throw 'BackupDirectory must be inside RepositoryRoot and Git-ignored.' }
        $backupPath = Join-Path $backupRoot ('settings-' + [guid]::NewGuid().ToString('N') + '.json')
        & git -C $repository check-ignore --quiet -- $backupPath
        if ($LASTEXITCODE -ne 0) { throw 'Backup path is not Git-ignored; no settings written.' }
    }
    $parentPath = Split-Path $settingsPath -Parent
    if ((Test-Path -LiteralPath $parentPath) -and ((Get-Item -LiteralPath $parentPath -Force).Attributes -band [IO.FileAttributes]::ReparsePoint)) { throw 'Settings directory cannot be a symlink/junction.' }
    if ($exists -and ((Get-Item -LiteralPath $settingsPath -Force).Attributes -band [IO.FileAttributes]::ReparsePoint)) { throw 'Settings file cannot be a symlink.' }
    $null = [IO.Directory]::CreateDirectory($parentPath)
    $temporary = Join-Path $parentPath ('.calva-install-' + [guid]::NewGuid().ToString('N') + '.tmp')
    try {
        [IO.File]::WriteAllText($temporary, $outputText, [Text.UTF8Encoding]::new($false))
        if ([IO.File]::Exists($settingsPath) -ne $exists -or
            ($exists -and [Convert]::ToBase64String([IO.File]::ReadAllBytes($settingsPath)) -cne [Convert]::ToBase64String($originalBytes))) { throw 'Settings changed during planning; no settings written.' }
        if ($exists) {
            $null = [IO.Directory]::CreateDirectory($backupRoot)
            [IO.File]::WriteAllBytes($backupPath, $originalBytes)
            [IO.File]::Replace($temporary, $settingsPath, [NullString]::Value)
        } else { [IO.File]::Move($temporary, $settingsPath) }
    } finally {
        if ([IO.File]::Exists($temporary)) { [IO.File]::Delete($temporary) }
    }
}
[pscustomobject]@{SettingsPath=$settingsPath; Applied=[bool]$Apply; Changed=$changed; BackupPath=$backupPath; Plan=@($plan.ToArray())}
