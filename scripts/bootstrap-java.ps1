[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$labRoot = Split-Path $PSScriptRoot -Parent
. (Join-Path $PSScriptRoot 'java-runtime.ps1')
$jdk = Get-LabJavaSettings $labRoot
$jdkRoot = [IO.Path]::GetFullPath((Join-Path $labRoot '.local/jdk'))
New-Item -ItemType Directory -Path $jdkRoot -Force | Out-Null
$guard = [IO.FileStream]::new((Join-Path $jdkRoot 'bootstrap.lock'),
    [IO.FileMode]::OpenOrCreate, [IO.FileAccess]::ReadWrite, [IO.FileShare]::None)
$staging = $null
try {
    if (Test-Path -LiteralPath $jdk.Home) {
        Get-LabJavaHome $labRoot | Out-Null
        & $jdk.Exe -version
        if ($LASTEXITCODE -ne 0) { throw 'Installed JDK did not start.' }
        return
    }
    $downloads = Join-Path $labRoot '.local/downloads'
    New-Item -ItemType Directory -Path $downloads -Force | Out-Null
    $archive = Join-Path $downloads $jdk.Config.archive.name
    if (-not (Test-Path -LiteralPath $archive)) {
        $partial = $archive + '.partial'
        Invoke-WebRequest -Uri $jdk.Config.archive.url -OutFile $partial
        if ((Get-FileHash -LiteralPath $partial -Algorithm SHA256).Hash -ine $jdk.Config.archive.sha256) {
            throw 'Downloaded JDK ZIP SHA-256 mismatch; refusing to cache it.'
        }
        Move-Item -LiteralPath $partial -Destination $archive
    }
    if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ine $jdk.Config.archive.sha256) {
        throw 'JDK ZIP SHA-256 mismatch; refusing to extract or execute.'
    }
    $staging = Join-Path $jdkRoot ('.extract-' + [guid]::NewGuid().ToString('N'))
    $extracted = [IO.Path]::GetFullPath((Join-Path $staging $jdk.Config.archive.rootDirectory))
    # Resolve and check both paths before moving a directory recursively.
    foreach ($path in @($staging, $extracted, $jdk.Home)) {
        if (-not $path.StartsWith($jdkRoot + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
            throw 'Unexpected JDK extraction path.'
        }
    }
    Expand-Archive -LiteralPath $archive -DestinationPath $staging
    $release = ConvertFrom-StringData (Get-Content -LiteralPath (Join-Path $extracted 'release') -Raw)
    if ($release.JAVA_VERSION.Trim('"') -ne $jdk.Config.version.Split('+')[0] -or
        $release.JAVA_RUNTIME_VERSION.Trim('"') -notin @($jdk.Config.version, "$($jdk.Config.version)-LTS")) {
        throw 'Unexpected JDK archive version.'
    }
    & (Join-Path $extracted 'bin/java.exe') -version
    if ($LASTEXITCODE -ne 0) { throw 'Extracted JDK did not start.' }
    Move-Item -LiteralPath $extracted -Destination $jdk.Home
    $jdk.Config.archive.sha256 | Set-Content -LiteralPath (Join-Path $jdk.Home '.bootstrap-complete')
    Get-LabJavaHome $labRoot | Out-Null
    Write-Host "Pinned JDK prepared at $($jdk.Home)"
} finally {
    try {
        if ($staging -and (Test-Path -LiteralPath $staging)) {
            $resolved = (Resolve-Path -LiteralPath $staging).Path
            if (-not $resolved.StartsWith($jdkRoot + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
                throw 'Refusing cleanup outside the JDK directory.'
            }
            Remove-Item -LiteralPath $resolved -Recurse -Force
        }
    } finally { $guard.Dispose() }
}
