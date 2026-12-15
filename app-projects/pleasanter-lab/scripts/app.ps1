[CmdletBinding()]
param(
    [Parameter(Position = 0)]
    [ValidateSet('build-codedefiner', 'init-db', 'build-web', 'run-web', 'build-repl', 'run-repl')]
    [string]$Action = 'init-db',
    [ValidateRange(0, 65535)]
    [int]$NreplPort = 0,
    [switch]$BrowserRepl
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$labRoot = [IO.Path]::GetFullPath((Join-Path $projectRoot '../..'))
$sourceRoot = Join-Path (Split-Path $projectRoot -Parent) 'pleasanter'
$runtimeRoot = Join-Path $projectRoot '.local/app'
$codeDefinerRoot = Join-Path $runtimeRoot 'Implem.CodeDefiner'
$appRoot = Join-Path $runtimeRoot 'Implem.Pleasanter'
$dbRoot = Join-Path $projectRoot '.local/db'
$dbScript = Join-Path $PSScriptRoot 'db.ps1'
$codeDefinerDll = Join-Path $codeDefinerRoot 'Implem.CodeDefiner.dll'
if ($BrowserRepl -and $Action -ne 'run-repl') { throw '-BrowserRepl requires run-repl.' }

function Open-WebGuard {
    New-Item -ItemType Directory -Path $runtimeRoot -Force | Out-Null
    try {
        [IO.FileStream]::new((Join-Path $runtimeRoot 'web-host.lock'),
            [IO.FileMode]::OpenOrCreate, [IO.FileAccess]::ReadWrite, [IO.FileShare]::None)
    } catch { throw 'Another Web host/build/initialization is active; stop it first.' }
}

function Get-DatabaseEnvironment {
    $connection = Get-Content -LiteralPath (Join-Path $dbRoot 'connection.json') -Raw | ConvertFrom-Json
    $accounts = Get-Content -LiteralPath (Join-Path $dbRoot 'pleasanter-accounts.json') -Raw | ConvertFrom-Json
    if ($connection.host -ne '127.0.0.1' -or $connection.port -ne 25432 -or
        $connection.database -ne 'postgres' -or $connection.user -ne 'postgres') {
        throw 'Unexpected DB endpoint.'
    }
    $settings = Get-Content -LiteralPath (Join-Path $appRoot 'App_Data/Parameters/Rds.json') -Raw | ConvertFrom-Json
    if ($settings.Dbms -ne 'PostgreSQL' -or $settings.Provider -ne 'Local' -or
        $settings.SaConnectionString -or $settings.OwnerConnectionString -or $settings.UserConnectionString) {
        throw 'Runtime DB settings must use the dedicated connection environment; run init-db first.'
    }
    $prefix = 'Implem.Pleasanter_Rds_PostgreSQL_'
    $endpoint = 'Server=127.0.0.1;Port=25432;'
    @{
        ($prefix + 'SaConnectionString') = $endpoint + "Database=postgres;UID=postgres;PWD=$($connection.password)"
        ($prefix + 'OwnerConnectionString') = $endpoint + "Database=#ServiceName#;UID=#ServiceName#_Owner;PWD=$($accounts.ownerPassword)"
        ($prefix + 'UserConnectionString') = $endpoint + "Database=#ServiceName#;UID=#ServiceName#_User;PWD=$($accounts.userPassword)"
    }
}

if (-not (Test-Path -LiteralPath (Join-Path $sourceRoot 'Implem.CodeDefiner/Implem.CodeDefiner.csproj'))) {
    throw 'Clone Pleasanter first; see this project README.md.'
}
if ($Action -eq 'build-codedefiner') {
    & (Join-Path $labRoot 'dotnet.ps1') build (Join-Path $sourceRoot 'Implem.CodeDefiner/Implem.CodeDefiner.csproj') `
        --configuration Release --output $codeDefinerRoot --nologo
    if ($LASTEXITCODE -ne 0) { throw 'CodeDefiner build failed.' }
    return
}
if ($Action -eq 'build-web') {
    $nodeRoot = Join-Path $projectRoot '.local/node-v24.24.0-win-x64'
    if (-not (Test-Path -LiteralPath (Join-Path $nodeRoot 'npm.cmd'))) {
        throw 'Run scripts/bootstrap-node.ps1 first.'
    }
    $guard = Open-WebGuard
    $savedPath = $env:PATH
    $savedNpmCache = [Environment]::GetEnvironmentVariable('npm_config_cache', 'Process')
    try {
        $env:PATH = "$nodeRoot;$savedPath"
        $env:npm_config_cache = Join-Path $projectRoot '.local/npm-cache'
        Push-Location (Join-Path $sourceRoot 'Implem.PleasanterFrontend/wwwroot')
        try {
            & (Join-Path $nodeRoot 'npm.cmd') ci --no-audit --no-fund
            if ($LASTEXITCODE -ne 0) { throw 'Frontend npm ci failed.' }
            & (Join-Path $nodeRoot 'npm.cmd') run build
            if ($LASTEXITCODE -ne 0) { throw 'Frontend build failed.' }
        } finally { Pop-Location }
        $published = Join-Path $runtimeRoot 'web-build'
        & (Join-Path $labRoot 'dotnet.ps1') publish (Join-Path $sourceRoot 'Implem.Pleasanter/Implem.Pleasanter.csproj') `
            --configuration Release --runtime win-x64 --self-contained false --output $published '/p:SkipBuildTask=true' --nologo
        if ($LASTEXITCODE -ne 0) { throw 'Web publish failed.' }
        # Keep the runtime's configured App_Data; publish has upstream defaults.
        & robocopy $published $appRoot /E /XD App_Data /R:0 /W:0 /NFL /NDL /NJH /NJS /NP
        if ($LASTEXITCODE -gt 7) { throw 'Web runtime deployment copy failed.' }
        $global:LASTEXITCODE = 0
        Write-Host "Web runtime prepared at $appRoot"
    } finally {
        $env:PATH = $savedPath
        [Environment]::SetEnvironmentVariable('npm_config_cache', $savedNpmCache, 'Process')
        $guard.Dispose()
    }
    return
}
if ($Action -eq 'build-repl') {
    $guard = Open-WebGuard
    try {
        $published = Join-Path $runtimeRoot 'repl-build'
        & (Join-Path $labRoot 'dotnet.ps1') publish (Join-Path $projectRoot 'PleasanterLab.csproj') `
            --configuration Release --runtime win-x64 --self-contained false --output $published '/p:SkipBuildTask=true' --nologo
        if ($LASTEXITCODE -ne 0) { throw 'REPL host publish failed.' }
        # Reuse configured data and the assets prepared by build-web.
        & robocopy $published $appRoot /E /XD App_Data wwwroot /R:0 /W:0 /NFL /NDL /NJH /NJS /NP
        if ($LASTEXITCODE -gt 7) { throw 'REPL runtime deployment copy failed.' }
        $global:LASTEXITCODE = 0
    } finally { $guard.Dispose() }
    return
}
if ($Action -in @('run-web', 'run-repl')) {
    $webDll = Join-Path $appRoot $(if ($Action -eq 'run-repl') { 'PleasanterLab.dll' } else { 'Implem.Pleasanter.dll' })
    if (-not (Test-Path -LiteralPath $webDll) -or
        -not (Test-Path -LiteralPath (Join-Path $appRoot 'app-data.ready'))) {
        throw 'Run init-db and build-web first.'
    }
    $guard = Open-WebGuard
    $wasRunning = $false
    $dbStarted = $false
    $savedEnvironment = @{}
    try {
        $wasRunning = (& $dbScript status).State -eq 'running'
        & $dbScript start
        $dbStarted = $true
        $environment = Get-DatabaseEnvironment
        $environment['ASPNETCORE_ENVIRONMENT'] = 'Production'
        $environment['PLEASANTER_LAB_BROWSER_ROOT'] = if ($BrowserRepl) { Join-Path $projectRoot 'browser/.local/public' } else { $null }
        foreach ($name in $environment.Keys) {
            $savedEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
            $value = if ($null -eq $environment[$name]) { [NullString]::Value } else { $environment[$name] }
            [Environment]::SetEnvironmentVariable($name, $value, 'Process')
        }
        Write-Host 'Pleasanter: http://127.0.0.1:25180 (Ctrl+C to stop)'
        Push-Location $appRoot
        try {
            $hostArguments = @($webDll)
            if ($Action -eq 'run-repl') { $hostArguments += @('--project-root', $projectRoot, '--nrepl', "$NreplPort") }
            $hostArguments += @('--contentRoot', $appRoot, '--urls', 'http://127.0.0.1:25180')
            & (Join-Path $labRoot 'dotnet.ps1') @hostArguments
            if ($LASTEXITCODE -ne 0) { throw "Web host exited with code $LASTEXITCODE." }
        } finally { Pop-Location }
    } finally {
        foreach ($name in $savedEnvironment.Keys) {
            $value = if ($null -eq $savedEnvironment[$name]) { [NullString]::Value } else { $savedEnvironment[$name] }
            [Environment]::SetEnvironmentVariable($name, $value, 'Process')
        }
        try { if ($dbStarted -and -not $wasRunning) { & $dbScript stop } }
        finally { $guard.Dispose() }
    }
    return
}
if (-not (Test-Path -LiteralPath $codeDefinerDll)) {
    throw 'Run scripts/app.ps1 build-codedefiner first.'
}

$guard = Open-WebGuard
$wasRunning = $true
try {
    $wasRunning = (& $dbScript status).State -eq 'running'
    & $dbScript start
    $db = Get-Content -LiteralPath (Join-Path $dbRoot 'connection.json') -Raw | ConvertFrom-Json
    if ($db.host -ne '127.0.0.1' -or $db.port -ne 25432 -or $db.database -ne 'postgres' -or $db.user -ne 'postgres') {
        throw 'Unexpected DB endpoint; refusing initialization.'
    }
    $accountsFile = Join-Path $dbRoot 'pleasanter-accounts.json'
    if (-not (Test-Path -LiteralPath $accountsFile)) {
        [ordered]@{
            ownerPassword = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
            userPassword = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
        } | ConvertTo-Json | Set-Content -LiteralPath $accountsFile -Encoding utf8
    }
    $appData = Join-Path $appRoot 'App_Data'
    $preparedFile = Join-Path $appRoot 'app-data.ready'
    if (-not (Test-Path -LiteralPath $preparedFile)) {
        New-Item -ItemType Directory -Path $appData -Force | Out-Null
        Get-ChildItem -LiteralPath (Join-Path $sourceRoot 'Implem.Pleasanter/App_Data') |
            Copy-Item -Destination $appData -Recurse -Force
        'App_Data copied from the local upstream checkout.' |
            Set-Content -LiteralPath $preparedFile -Encoding utf8
    }
    # JSON values take precedence over environment variables. Clear the upstream
    # placeholders in the private runtime copy; keep all passwords out of it.
    $rdsFile = Join-Path $appData 'Parameters/Rds.json'
    $rds = Get-Content -LiteralPath $rdsFile -Raw | ConvertFrom-Json
    $rds.Dbms = 'PostgreSQL'
    $rds.Provider = 'Local'
    $rds.SaConnectionString = $null
    $rds.OwnerConnectionString = $null
    $rds.UserConnectionString = $null
    $rds | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $rdsFile -Encoding utf8
    $service = Get-Content -LiteralPath (Join-Path $appData 'Parameters/Service.json') -Raw | ConvertFrom-Json
    if ($service.Name -ne 'Implem.Pleasanter') { throw 'Unexpected service/database name.' }

    $start = [Diagnostics.ProcessStartInfo]::new((Join-Path $labRoot '.dotnet/dotnet.exe'))
    $start.WorkingDirectory = $codeDefinerRoot
    $start.UseShellExecute = $false
    $start.CreateNoWindow = $true
    $start.RedirectStandardInput = $true
    $start.RedirectStandardOutput = $true
    $start.RedirectStandardError = $true
    foreach ($argument in @($codeDefinerDll, '_rds', '/p', $appRoot, '/l', 'ja', '/z', 'Tokyo Standard Time', '/y')) {
        $start.ArgumentList.Add($argument)
    }
    $environment = Get-DatabaseEnvironment
    foreach ($name in $environment.Keys) { $start.Environment[$name] = $environment[$name] }
    $process = [Diagnostics.Process]::new()
    $process.StartInfo = $start
    try {
        $process.Start() | Out-Null
        $process.StandardInput.Close()
        $stdout = $process.StandardOutput.ReadToEndAsync()
        $stderr = $process.StandardError.ReadToEndAsync()
        if (-not $process.WaitForExit(300000)) {
            $process.Kill($true)
            throw 'CodeDefiner exceeded five minutes; partial DB state is retained for inspection.'
        }
        $log = $stdout.GetAwaiter().GetResult() + $stderr.GetAwaiter().GetResult()
        $log | Set-Content -LiteralPath (Join-Path $runtimeRoot 'codedefiner-last.log') -Encoding utf8
        if ($process.ExitCode -ne 0 -or $log -match '<ERROR>') {
            throw 'CodeDefiner reported an error; inspect .local/app/codedefiner-last.log locally.'
        }
    } finally { $process.Dispose() }

    # CodeDefiner catches some exceptions without returning a nonzero exit code.
    # Check actual DB state rather than trusting the process exit code alone.
    $tables = & $dbScript sql -Database 'Implem.Pleasanter' -Sql `
        "SELECT count(*) FROM information_schema.tables WHERE table_name IN ('Users','Tenants','Sites','Items')"
    $roles = & $dbScript sql -Sql `
        "SELECT count(*) FROM pg_roles WHERE rolname IN ('Implem.Pleasanter_Owner','Implem.Pleasanter_User') AND rolcanlogin"
    $users = & $dbScript sql -Database 'Implem.Pleasanter' -Sql 'SELECT count(*) FROM "Implem.Pleasanter"."Users"'
    $tenants = & $dbScript sql -Database 'Implem.Pleasanter' -Sql 'SELECT count(*) FROM "Implem.Pleasanter"."Tenants"'
    if ([string]$tables -ne '4' -or [string]$roles -ne '2') {
        throw 'Pleasanter DB verification failed; inspect the local CodeDefiner log.'
    }
    Write-Host "Initialized Implem.Pleasanter: core tables=$tables, DB roles=$roles, users=$users, tenants=$tenants."
    Write-Host 'Language: ja; time zone: Tokyo Standard Time. Web application is not started.'
} finally {
    try { if (-not $wasRunning) { & $dbScript stop } }
    finally { $guard.Dispose() }
}
