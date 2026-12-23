#requires -Version 7.4
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$installer = Join-Path $PSScriptRoot '../scripts/install-calva-connect.ps1'
$tempBase = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
$testRoot = Join-Path $tempBase ('calva-install-test-' + [guid]::NewGuid().ToString('N'))
$repo = Join-Path $testRoot 'checkout with spaces'
$workspace = Join-Path $testRoot 'different workspace'
$settingsFile = Join-Path $workspace '.vscode/settings.json'
$sourceFile = Join-Path $repo '.vscode/calva-connect.json'
$backup = Join-Path $repo '.private/backups'
$caseCount = 0

function Assert([bool]$Condition, [string]$Message) { if (-not $Condition) { throw $Message } }
function Save-Json([string]$Path, $Value) {
    $null = [IO.Directory]::CreateDirectory((Split-Path $Path -Parent))
    [IO.File]::WriteAllText($Path, (ConvertTo-Json -InputObject $Value -Depth 30), [Text.UTF8Encoding]::new($false))
}
function Source-Entry {
    return [ordered]@{name='Example JVM'; projectType='generic'; projectRootPath=@('repl engine');
        cljsType='none'; nReplPortFile=@('.nrepl-port'); selectedPortBehaviour='prompt'; replSessionNames=@{primary='example'}}
}
function Save-Source { Save-Json $sourceFile @{'calva.replConnectSequences'=@((Source-Entry))} }
function Install([switch]$Apply) { & $installer -RepositoryRoot $repo -WorkspaceRoot $workspace -BackupDirectory $backup -Apply:$Apply }
function Assert-Rejected([scriptblock]$Operation, [string]$Pattern) {
    $existed = Test-Path -LiteralPath $settingsFile
    $bytes = if ($existed) { [Convert]::ToBase64String([IO.File]::ReadAllBytes($settingsFile)) } else { '' }
    $caught = $false
    try { $null = & $Operation } catch { $caught = $true; Assert ($_.Exception.Message -match $Pattern) "Unexpected rejection: $($_.Exception.Message)" }
    Assert $caught 'Expected rejection'
    Assert ((Test-Path -LiteralPath $settingsFile) -eq $existed) 'Rejection changed file existence'
    if ($existed) { Assert ([Convert]::ToBase64String([IO.File]::ReadAllBytes($settingsFile)) -ceq $bytes) 'Rejection modified settings bytes' }
    $script:caseCount++
}

try {
    $null = [IO.Directory]::CreateDirectory((Join-Path $repo 'repl engine'))
    $null = [IO.Directory]::CreateDirectory($workspace)
    & git init --quiet $repo
    if ($LASTEXITCODE -ne 0) { throw 'Cannot create isolated Git fixture.' }
    [IO.File]::WriteAllText((Join-Path $repo '.gitignore'), '/.private/')
    Save-Source

    # Preview creates neither settings nor backup directories.
    $preview = Install
    Assert ($preview.Changed -and -not $preview.Applied -and $preview.Plan[0].Action -eq 'Add') 'Missing-file preview failed'
    Assert (-not (Test-Path $settingsFile) -and -not (Test-Path $backup)) 'Preview wrote files'
    $applied = Install -Apply
    Assert ($applied.Plan[0].ProjectRoot -eq $preview.Plan[0].ProjectRoot -and $applied.Plan[0].Action -eq $preview.Plan[0].Action) 'Preview/apply mismatch'
    $data = Get-Content -Raw $settingsFile | ConvertFrom-Json -AsHashtable
    $entry = $data['calva.replConnectSequences'][0]
    $resolved = [IO.Path]::GetFullPath([IO.Path]::Combine($workspace, ($entry.projectRootPath -join [IO.Path]::DirectorySeparatorChar)))
    Assert ($resolved -eq (Join-Path $repo 'repl engine')) 'Outside-workspace absolute root resolution failed'
    Assert ((Join-Path $resolved ($entry.nReplPortFile -join '/')) -eq (Join-Path $repo 'repl engine/.nrepl-port')) 'Port path is not project-root relative'
    $caseCount++

    $time = (Get-Item $settingsFile).LastWriteTimeUtc
    $bytes = [Convert]::ToBase64String([IO.File]::ReadAllBytes($settingsFile))
    $reuse = Install -Apply
    Assert (-not $reuse.Changed -and $reuse.Plan[0].Action -eq 'Reuse') 'Repeat did not reuse'
    Assert ((Get-Item $settingsFile).LastWriteTimeUtc -eq $time -and [Convert]::ToBase64String([IO.File]::ReadAllBytes($settingsFile)) -ceq $bytes) 'Repeat rewrote file'
    Assert (-not (Test-Path $backup)) 'Repeat created backup'
    $caseCount++

    # Existing settings without the array, including large numeric values.
    [IO.File]::WriteAllText($settingsFile, '{"unrelated":{"localOnly":"do-not-log"},"large":9007199254740993}')
    $original = [IO.File]::ReadAllText($settingsFile)
    $preview = Install
    Assert ([IO.File]::ReadAllText($settingsFile) -ceq $original) 'Existing preview changed settings'
    $applied = Install -Apply
    Assert ([IO.File]::ReadAllText($applied.BackupPath) -ceq $original) 'Backup differs from original'
    $data = Get-Content -Raw $settingsFile | ConvertFrom-Json -AsHashtable
    Assert ($data.unrelated.localOnly -eq 'do-not-log' -and $data.large -eq 9007199254740993L) 'Other setting changed'
    Assert ($applied.Plan[0].Action -eq $preview.Plan[0].Action) 'Existing preview/apply mismatch'
    $caseCount++

    # Unrelated sequence and user properties survive; relative path inside workspace.
    $workspace = $testRoot
    $settingsFile = Join-Path $workspace '.vscode/settings.json'
    $other = @{name='Unrelated';projectType='generic';projectRootPath=@('other');custom='local-value'}
    Save-Json $settingsFile @{'calva.replConnectSequences'=@($other);'editor.wordWrap'='on'}
    $null = Install -Apply
    $data = Get-Content -Raw $settingsFile | ConvertFrom-Json -AsHashtable
    Assert ($data['calva.replConnectSequences'].Count -eq 2 -and $data['calva.replConnectSequences'][0].custom -eq 'local-value' -and $data['editor.wordWrap'] -eq 'on') 'Unrelated sequence/settings changed'
    Assert (($data['calva.replConnectSequences'][1].projectRootPath -join '/') -eq 'checkout with spaces/repl engine') 'Inside-workspace relative path failed'
    $caseCount++

    # Equivalent manual entry with an absolute spelling is reused without write.
    $data['calva.replConnectSequences'][1].projectRootPath=@((Join-Path $repo 'repl engine').Replace('\','/'))
    Save-Json $settingsFile $data
    $time=(Get-Item $settingsFile).LastWriteTimeUtc
    Assert (-not (Install -Apply).Changed) 'Equivalent manual entry was not reused'
    Assert ((Get-Item $settingsFile).LastWriteTimeUtc -eq $time) 'Manual equivalent was rewritten'
    $caseCount++

    foreach ($change in @('same-name','same-target','extra-user-setting','ambiguous')) {
        $entry=Source-Entry
        $entry.projectRootPath=@((Join-Path $repo 'repl engine'))
        switch ($change) {
            'same-name' { $entry.projectRootPath=@('different') }
            'same-target' { $entry.name='Another name' }
            'extra-user-setting' { $entry['fallbackPort']=12345 }
        }
        $entries = if ($change -eq 'ambiguous') { @($entry,$entry) } else { @($entry) }
        Save-Json $settingsFile @{'calva.replConnectSequences'=@($entries)}
        Assert-Rejected { Install -Apply } 'conflict|Ambiguous'
    }

    foreach ($invalid in @('[]','{"calva.replConnectSequences":{}}','{"x":1,}', '{/*comment*/"x":1}', '{"x":1,"x":2}', '{"password":"do-not-log"')) {
        [IO.File]::WriteAllText($settingsFile,$invalid)
        Assert-Rejected { Install -Apply } 'JSON|array|object'
    }
    [IO.File]::WriteAllBytes($settingsFile, [byte[]]@(255,254,123,0,125,0))
    Assert-Rejected { Install -Apply } 'UTF-8'

    Save-Json $settingsFile @{}
    foreach ($invalidSource in @('launch','traversal','missing-root','bad-type','bad-session','port-traversal')) {
        $entry=Source-Entry
        switch ($invalidSource) {
            'launch' { $entry['customJackInCommandLine']='do-not-run' }
            'traversal' { $entry.projectRootPath=@('..') }
            'missing-root' { $entry.projectRootPath=@('absent') }
            'bad-type' { $entry.projectType='custom' }
            'bad-session' { $entry.replSessionNames=@{primary='bad key'} }
            'port-traversal' { $entry.nReplPortFile=@('..','.nrepl-port') }
        }
        Save-Json $sourceFile @{'calva.replConnectSequences'=@($entry)}
        Assert-Rejected { Install -Apply } 'unsupported|relative|exist|requires'
    }
    Save-Source
    Assert-Rejected { & $installer -RepositoryRoot $repo -WorkspaceRoot $workspace -Apply } 'BackupDirectory'
    Assert-Rejected { & $installer -RepositoryRoot $repo -WorkspaceRoot $workspace -BackupDirectory (Join-Path $repo 'tracked-backups') -Apply } 'Git-ignored'
    Assert-Rejected { & $installer -RepositoryRoot $repo -WorkspaceRoot $workspace -BackupDirectory $testRoot -Apply } 'inside RepositoryRoot'
    Assert-Rejected { & $installer -RepositoryRoot (Join-Path $testRoot 'absent') -WorkspaceRoot $workspace -Apply } 'exist|find'

    # Windows replacement failure leaves the original intact and cleans its temp file.
    if ($IsWindows) {
        $lock = [IO.File]::Open($settingsFile, [IO.FileMode]::Open, [IO.FileAccess]::Read, [IO.FileShare]::Read)
        try { Assert-Rejected { Install -Apply } 'Replace|process|access' }
        finally { $lock.Dispose() }
        Assert (@(Get-ChildItem -LiteralPath (Split-Path $settingsFile -Parent) -Filter '.calva-install-*.tmp' -Force).Count -eq 0) 'Failed replace left a temp file'
    }

    $entry=Source-Entry
    Save-Json $sourceFile @{'calva.replConnectSequences'=@($entry,$entry)}
    Assert-Rejected { Install -Apply } 'Duplicate source'
    $entry.Remove('nReplPortFile')
    Save-Json $sourceFile @{'calva.replConnectSequences'=@($entry)}
    Assert-Rejected { Install -Apply } 'requires property'

    # A later conflict rejects the entire batch, even if the first entry could be added.
    $first=Source-Entry; $first.name='New first'; $first.projectRootPath=@('.')
    $second=Source-Entry
    Save-Json $sourceFile @{'calva.replConnectSequences'=@($first,$second)}
    $local=Source-Entry; $local.selectedPortBehaviour='connect'; $local.projectRootPath=@((Join-Path $repo 'repl engine'))
    Save-Json $settingsFile @{'calva.replConnectSequences'=@($local)}
    Assert-Rejected { Install -Apply } 'conflict'

    Write-Output "PASS: $caseCount isolated cases; preview/apply, reuse, preservation, paths, backups, conflicts and invalid/JSONC refusal. No real settings or REPL touched."
} finally {
    $resolved = [IO.Path]::GetFullPath($testRoot)
    if (-not $resolved.StartsWith($tempBase, [StringComparison]::OrdinalIgnoreCase) -or (Split-Path $resolved -Leaf) -notlike 'calva-install-test-*') { throw 'Unsafe test cleanup path.' }
    if (Test-Path -LiteralPath $resolved) { Remove-Item -LiteralPath $resolved -Recurse -Force }
}
