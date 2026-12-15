# Shared by Java callers; importing this file does not change the environment.
function Get-LabJavaSettings([string]$LabRoot) {
    $config = Get-Content -LiteralPath (Join-Path $LabRoot 'java.json') -Raw | ConvertFrom-Json
    if ($config.distribution -ne 'temurin' -or $config.platform -ne 'windows-x64' -or
        $config.version -notmatch '^\d+(\.\d+){0,3}\+\d+$' -or
        $config.archive.sha256 -notmatch '^[0-9a-f]{64}$' -or
        $config.archive.name -notmatch '^[A-Za-z0-9_.+-]+\.zip$' -or
        $config.archive.rootDirectory -notmatch '^jdk-[0-9.+-]+$' -or
        $config.archive.url -notlike 'https://github.com/adoptium/*') {
        throw 'Invalid java.json; check the pinned Temurin archive settings.'
    }
    $javaHome = [IO.Path]::GetFullPath((Join-Path $LabRoot ".local/jdk/temurin-$($config.version)"))
    [pscustomobject]@{ Config=$config; Home=$javaHome; Exe=(Join-Path $javaHome 'bin/java.exe') }
}

function Get-LabJavaHome([string]$LabRoot) {
    $jdk = Get-LabJavaSettings $LabRoot
    $marker = Join-Path $jdk.Home '.bootstrap-complete'
    if (-not (Test-Path -LiteralPath $jdk.Exe) -or
        -not (Test-Path -LiteralPath (Join-Path $jdk.Home 'bin/javac.exe')) -or
        -not (Test-Path -LiteralPath $marker) -or
        (Get-Content -LiteralPath $marker -Raw).Trim() -ne $jdk.Config.archive.sha256) {
        throw 'Pinned JDK is not prepared. Run scripts/bootstrap-java.ps1.'
    }
    $release = ConvertFrom-StringData (Get-Content -LiteralPath (Join-Path $jdk.Home 'release') -Raw)
    if ($release.JAVA_VERSION.Trim('"') -ne $jdk.Config.version.Split('+')[0] -or
        $release.JAVA_RUNTIME_VERSION.Trim('"') -notin @($jdk.Config.version, "$($jdk.Config.version)-LTS")) {
        throw 'Installed JDK version differs from java.json; run scripts/bootstrap-java.ps1.'
    }
    $jdk.Home
}

function Invoke-WithLabJava([string]$LabRoot, [scriptblock]$Action) {
    $javaHome = Get-LabJavaHome $LabRoot
    $savedHome = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'Process')
    $savedPath = [Environment]::GetEnvironmentVariable('PATH', 'Process')
    try {
        $env:JAVA_HOME = $javaHome
        $env:PATH = (Join-Path $javaHome 'bin') + ';' + $savedPath
        & $Action
    } finally {
        foreach ($entry in @(@('JAVA_HOME', $savedHome), @('PATH', $savedPath))) {
            $value = if ($null -eq $entry[1]) { [NullString]::Value } else { $entry[1] }
            [Environment]::SetEnvironmentVariable($entry[0], $value, 'Process')
        }
    }
}
