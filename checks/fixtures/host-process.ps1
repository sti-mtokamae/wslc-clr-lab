param([string]$Mode, [Parameter(ValueFromRemainingArguments=$true)][string[]]$Values)

[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
switch ($Mode) {
    'arguments' { ConvertTo-Json -InputObject @($Values) -Compress }
    'output' {
        [Console]::Out.Write(('o' * 262144))
        [Console]::Error.Write(('e' * 262144))
        exit 7
    }
    'wait' { Start-Sleep -Seconds 60 }
    'stream' {
        [Console]::Out.Write(('o' * 262144) + 'ready')
        [Console]::Out.Flush()
        [Console]::Error.Write(('e' * 262144) + 'ready')
        [Console]::Error.Flush()
        Start-Sleep -Seconds 60
    }
    default { throw "Unknown test mode: $Mode" }
}
