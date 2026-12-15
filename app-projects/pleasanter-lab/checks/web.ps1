param([ValidateRange(1, 300)][int]$WaitSeconds = 120)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$baseUrl = 'http://127.0.0.1:25180'
$deadline = [DateTime]::UtcNow.AddSeconds($WaitSeconds)
$page = $null
do {
    try { $page = Invoke-WebRequest -Uri $baseUrl -TimeoutSec 5; break }
    catch {
        if ([DateTime]::UtcNow -ge $deadline) { throw }
        Start-Sleep -Seconds 1
    }
} while ($true)
if ($page.StatusCode -ne 200 -or $page.Content -notmatch '<input\b[^>]*\btype="password"') {
    throw 'Expected the unauthenticated login page.'
}
$paths = @([regex]::Matches($page.Content, '(?:src|href)="(?<path>/[^"<>]+\.(?:css|js)(?:\?[^"<>]*)?)"') |
    ForEach-Object { [Net.WebUtility]::HtmlDecode($_.Groups['path'].Value) } | Select-Object -Unique)
$scripts = @($paths | Where-Object { $_ -match '\.js(?:\?|$)' } | Select-Object -First 3)
$styles = @($paths | Where-Object { $_ -match '\.css(?:\?|$)' } | Select-Object -First 3)
if ($scripts.Count -eq 0 -or $styles.Count -eq 0) { throw 'Login page has no script/style references.' }
foreach ($path in @($scripts) + @($styles)) {
    $asset = Invoke-WebRequest -Uri ($baseUrl + $path) -TimeoutSec 10
    if ($asset.StatusCode -ne 200 -or $asset.Headers.'Content-Type' -match 'text/html') {
        throw "Static asset was not served correctly: $path"
    }
}
$dbScript = Join-Path $projectRoot 'scripts/db.ps1'
$users = & $dbScript sql -Database 'Implem.Pleasanter' -Sql 'SELECT count(*) FROM "Implem.Pleasanter"."Users"'
$tenants = & $dbScript sql -Database 'Implem.Pleasanter' -Sql 'SELECT count(*) FROM "Implem.Pleasanter"."Tenants"'
if ([int]$users -lt 1 -or [int]$tenants -lt 1) { throw 'Initial application users/tenants are absent.' }
[pscustomobject]@{
    Url = $baseUrl
    LoginStatus = $page.StatusCode
    ScriptsChecked = $scripts.Count
    StylesChecked = $styles.Count
    Users = $users
    Tenants = $tenants
}
