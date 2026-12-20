[CmdletBinding(DefaultParameterSetName = 'Http')]
param(
    [Parameter(Mandatory, ParameterSetName = 'Http')][string]$Url,
    [Parameter(Mandatory, ParameterSetName = 'Http')][int[]]$ExpectedStatuses,
    [Parameter(Mandatory, ParameterSetName = 'Postgres')][string]$Container,
    [Parameter(ParameterSetName = 'Postgres')][string]$DatabaseHost = '127.0.0.1',
    [Parameter(ParameterSetName = 'Postgres')][ValidateRange(1, 65535)][int]$Port = 5432,
    [Parameter(ParameterSetName = 'Postgres')][string]$User = 'postgres',
    [Parameter(ParameterSetName = 'Postgres')][string]$Database = 'postgres',
    [Parameter(ParameterSetName = 'Postgres')][string]$Executable = 'wslc.exe',
    [ValidateRange(1, 2147483647)][int]$TimeoutMs = 5000,
    [ValidateRange(1, 2147483647)][int]$IntervalMs = 250,
    [ValidateRange(1, 2147483647)][int]$ProbeTimeoutMs = 0
)

$ErrorActionPreference = 'Stop'
$labRoot = Split-Path $PSScriptRoot -Parent
if (-not ('WslcClrLab.HostReadiness' -as [type])) {
    Add-Type -Path (Join-Path $labRoot 'HostReadiness.cs')
}
if ($PSCmdlet.ParameterSetName -eq 'Http') {
    $plan = [WslcClrLab.HostReadiness]::HttpPlan($Url, $ExpectedStatuses)
} else {
    $plan = [WslcClrLab.HostReadiness]::PostgresPlan($Container)
    $plan.Host = $DatabaseHost
    $plan.Port = $Port
    $plan.User = $User
    $plan.Database = $Database
    $plan.Executable = $Executable
}
$plan.TimeoutMs = $TimeoutMs
$plan.IntervalMs = $IntervalMs
if ($PSBoundParameters.ContainsKey('ProbeTimeoutMs')) { $plan.ProbeTimeoutMs = $ProbeTimeoutMs }
if ($PSCmdlet.ParameterSetName -eq 'Http') {
    [WslcClrLab.HostReadiness]::Wait($plan)
} else {
    if (-not ('WslcClrLab.HostProcess' -as [type])) {
        Add-Type -Path (Join-Path $labRoot 'HostProcess.cs')
    }
    $runner = [Func[WslcClrLab.ReadinessCommand, WslcClrLab.ReadinessProcessResult]] {
        param($command)
        $processResult = [WslcClrLab.HostProcess]::Run($command.Executable, $command.Arguments, $command.TimeoutMs)
        [WslcClrLab.ReadinessProcessResult]::new($processResult.ExitCode, $processResult.StandardOutput,
            $processResult.StandardError, $processResult.TimedOut, $processResult.ElapsedMs)
    }
    [WslcClrLab.HostReadiness]::Wait($plan, $runner)
}
