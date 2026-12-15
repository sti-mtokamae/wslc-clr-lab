[CmdletBinding()]
param([switch]$Disabled)
$ErrorActionPreference = 'Stop'
$response = Invoke-WebRequest http://127.0.0.1:25180/ -Headers @{Accept='text/html'} -TimeoutSec 30
$script = '/__browser-repl/js/main.js'
if ($Disabled) {
    if ($response.Content.Contains($script)) { throw 'Browser REPL was injected without opt-in.' }
    'PASS: normal host HTML has no browser REPL script.'
    return
}
if (-not $response.Content.Contains($script)) { throw 'Missing browser REPL script.' }
if ([string]$response.Headers['Cache-Control'] -ne 'no-store') { throw 'Development HTML must not be cached.' }
$js = Invoke-WebRequest "http://127.0.0.1:25180$script" -TimeoutSec 30
if ([string]$js.Headers['Content-Type'] -notmatch 'javascript') { throw 'Generated script did not return JavaScript.' }
'PASS: opt-in HTML injection and generated JavaScript delivery.'
