param([string]$PortFile)
$ErrorActionPreference = 'Stop'
$listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 0)
$listener.Start()
try {
    $port = $listener.LocalEndpoint.Port
    if ($PortFile) { [IO.File]::WriteAllText($PortFile, [string]$port) }
    Write-Host "Readiness fixture: http://127.0.0.1:$port (Ctrl+C to stop)"
    while ($true) {
        if (-not $listener.Pending()) { Start-Sleep -Milliseconds 50; continue }
        $client = $listener.AcceptTcpClient()
        try {
            $stream = $client.GetStream()
            $stream.ReadTimeout = 3000
            $reader = [IO.StreamReader]::new($stream)
            $request = $reader.ReadLine()
            while ($reader.ReadLine()) {}
            $path = ($request -split ' ')[1]
            if ($path -eq '/drop') { continue }
            if ($path -eq '/slow') { Start-Sleep -Seconds 2 }
            $status = switch ($path) { '/unavailable' { '503 Service Unavailable' }; '/redirect' { '302 Found' }; default { '200 OK' } }
            $header = "HTTP/1.1 $status`r`nLocation: /ready`r`nContent-Length: 0`r`nConnection: close`r`n`r`n"
            $bytes = [Text.Encoding]::ASCII.GetBytes($header)
            $stream.Write($bytes, 0, $bytes.Length)
        } catch [IO.IOException] {
            # A readiness timeout can close the client before this response.
        } finally { $client.Dispose() }
    }
} finally { $listener.Stop() }
