[CmdletBinding()]
param(
    [ValidateSet('watch', 'compile', 'stop')][string]$Action = 'watch',
    [string]$ProjectRoot = (Split-Path $PSScriptRoot -Parent),
    [ValidatePattern('^[A-Za-z][A-Za-z0-9_-]*$')][string]$Build = 'browser'
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$labRoot = Split-Path $root -Parent
. (Join-Path $labRoot 'scripts/java-runtime.ps1')
Get-LabJavaHome $labRoot | Out-Null
$project = (Resolve-Path -LiteralPath $ProjectRoot).Path
if (-not (Test-Path -LiteralPath (Join-Path $project 'shadow-cljs.edn'))) { throw 'Missing shadow-cljs.edn.' }
$nodeRoot = Join-Path $root '.local/node-v24.24.0-win-x64'
$runner = Join-Path $root 'node_modules/shadow-cljs/cli/runner.js'
if (-not (Test-Path -LiteralPath $runner)) { throw 'Run browser-repl/scripts/bootstrap.ps1 first.' }
if ($project -eq $root -and $Action -ne 'stop') {
    New-Item -ItemType Directory -Path (Join-Path $root '.local/public') -Force | Out-Null
    Copy-Item -LiteralPath (Join-Path $root 'index.html') -Destination (Join-Path $root '.local/public/index.html') -Force
}
$savedPath = $env:PATH
try {
    $env:PATH = "$nodeRoot;$savedPath"
    Push-Location $project
    try {
        $arguments = @($runner, $Action)
        if ($Action -ne 'stop') { $arguments += $Build }
        Invoke-WithLabJava $labRoot { & (Join-Path $nodeRoot 'node.exe') @arguments }
        if ($LASTEXITCODE -ne 0) { throw "shadow-cljs $Action failed." }
    } finally { Pop-Location }
} finally { $env:PATH = $savedPath }
