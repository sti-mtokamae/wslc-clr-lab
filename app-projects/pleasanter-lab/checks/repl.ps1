[CmdletBinding()]
param([switch]$StopHost)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$portFile = Join-Path $projectRoot '.nrepl-port'
$port = [int](Get-Content -LiteralPath $portFile)

function Eval([string]$Code, [switch]$Stopping) {
    $message = 'd'
    foreach ($entry in ([ordered]@{code=$Code; id='pleasanter-check'; ns='user'; op='eval'}).GetEnumerator()) {
        foreach ($value in @($entry.Key, $entry.Value)) {
            $message += [Text.Encoding]::UTF8.GetByteCount($value).ToString() + ':' + $value
        }
    }
    $message += 'e'
    $client = [Net.Sockets.TcpClient]::new()
    try {
        $client.Connect('127.0.0.1', $port)
        $stream = $client.GetStream()
        $stream.ReadTimeout = 30000
        $bytes = [Text.Encoding]::UTF8.GetBytes($message)
        $stream.Write($bytes, 0, $bytes.Length)
        $reply = ''
        $buffer = [byte[]]::new(16384)
        while ($reply -notmatch '4:done') {
            try { $read = $stream.Read($buffer, 0, $buffer.Length) }
            catch [IO.IOException] { if ($Stopping) { break }; throw }
            if ($read -eq 0) { if ($Stopping) { break }; throw 'nREPL disconnected before completion.' }
            $reply += [Text.Encoding]::UTF8.GetString($buffer, 0, $read)
        }
        if (-not $Stopping) {
            if ($reply -match 'eval-error|root-ex|2:ex') { throw "REPL evaluation failed: $reply" }
            $reply
        }
    } finally { $client.Dispose() }
}

$reply = Eval '(str "CHECK:" PleasanterLab.App/ProcessId)'
if ($reply -notmatch 'CHECK:(\d+)') { throw 'Missing process ID.' }
$hostPid = [int]$Matches[1]
$listeners = netstat -ano -p tcp
if (-not ($listeners -match "127\.0\.0\.1:25180\s+.*LISTENING\s+$hostPid\s*$")) {
    throw 'HTTP listener and REPL are not in the same process.'
}
Eval '(require ''[pleasanter-lab.recipes :as r]) (assert (= "Implem.Pleasanter" (:service-name (r/status)))) (assert (seq (r/authorization-service-type))) (assert (pos? (r/user-count))) :host-di-db-ok' | Out-Null
$original = Eval '@pleasanter-lab.recipes/response-tag'
if ($original -notmatch '5:value3:nil') { throw 'Reset the experimental response-tag to nil before this check.' }
try {
    Eval '(reset! pleasanter-lab.recipes/response-tag "from-clojureclr")' | Out-Null
    $response = Invoke-WebRequest http://127.0.0.1:25180/ -TimeoutSec 30
    if ([string]$response.Headers['X-Pleasanter-Lab'] -ne 'from-clojureclr') { throw 'Recipe header was not applied.' }
    Eval '(in-ns ''pleasanter-lab.recipes) (defn before-request [context] (PleasanterLab.App/ResponseHeader context "X-Pleasanter-Lab" "redefined"))' | Out-Null
    $response = Invoke-WebRequest http://127.0.0.1:25180/ -TimeoutSec 30
    if ([string]$response.Headers['X-Pleasanter-Lab'] -ne 'redefined') { throw 'Live function redefinition was not applied.' }
} finally {
    Eval '(pleasanter-lab.recipes/reload!) (reset! pleasanter-lab.recipes/response-tag nil)' | Out-Null
}
Write-Output "PASS: HTTP/nREPL PID=$hostPid; host, scoped DI, DB User read, live function redefinition."
if ($StopHost) {
    $idle = [Net.Sockets.TcpClient]::new()
    try {
        $idle.Connect('127.0.0.1', $port)
        Eval '(PleasanterLab.App/Stop)' -Stopping
        $timer = [Diagnostics.Stopwatch]::StartNew()
        while (Get-Process -Id $hostPid -ErrorAction SilentlyContinue) {
            if ($timer.Elapsed.TotalSeconds -gt 30) { throw 'Host did not exit with an idle client.' }
            Start-Sleep -Milliseconds 200
        }
        if (Test-Path -LiteralPath $portFile) { throw 'Port file remained after shutdown.' }
        Write-Output 'PASS: idle-client shutdown and port-file cleanup. The launcher restores the prior DB state.'
    } finally { $idle.Dispose() }
}
