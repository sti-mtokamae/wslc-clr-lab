[CmdletBinding()]
param(
    [string]$JoyrideDirectory = (Join-Path ([Environment]::GetFolderPath('UserProfile')) '.config/joyride'),
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
$sourceFile = Join-Path $PSScriptRoot 'joyride/repository_repl.cljs'
$scriptDirectory = Join-Path $JoyrideDirectory 'scripts'
$targetFile = Join-Path $scriptDirectory 'repository_repl.cljs'
if (-not (Test-Path -LiteralPath $sourceFile)) { throw 'Launcher source is missing.' }
if (Test-Path -LiteralPath $targetFile) {
    if ((Get-FileHash -LiteralPath $sourceFile).Hash -eq (Get-FileHash -LiteralPath $targetFile).Hash) {
        Write-Output "Already installed: $targetFile"
        return
    }
    if (-not $Force) { throw "Launcher already exists: $targetFile. Review it before using -Force." }
}
New-Item -ItemType Directory -Force -Path $scriptDirectory | Out-Null
Copy-Item -LiteralPath $sourceFile -Destination $targetFile
Write-Output "Installed common Joyride script: $targetFile"
Write-Output 'Open a file in the target repository, then run Joyride: Run User Script > repository_repl.cljs.'
