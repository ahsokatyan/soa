param([switch]$ClientOnly)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$runtimeDir = Join-Path $projectRoot '.runtime'
if (-not (Test-Path "$runtimeDir/config/local.json")) { Write-Host 'Nothing configured.'; exit 0 }
$settings = Get-Content -Raw -LiteralPath "$runtimeDir/config/local.json" | ConvertFrom-Json
function Stop-LocalProcess([string]$Service, [string]$CommandPath) {
    $pidFile = Join-Path $runtimeDir "config/$Service.pid"
    if (-not (Test-Path -LiteralPath $pidFile)) { return }
    $processId = [int](Get-Content -LiteralPath $pidFile)
    $process = Get-CimInstance Win32_Process -Filter "ProcessId=$processId"
    if ($process -and $process.CommandLine -match [regex]::Escape($CommandPath)) {
        $running = [Diagnostics.Process]::GetProcessById($processId)
        $running.Kill()
        if (-not $running.WaitForExit(10000)) { throw "$Service did not exit." }
        Write-Host "$Service stopped."
    }
    Remove-Item -LiteralPath $pidFile
}
Stop-LocalProcess 'hr' (Join-Path $runtimeDir 'apps/hr-service.jar')
if (-not $ClientOnly) {
    Stop-LocalProcess 'mule' "-Dmule.base=$runtimeDir"
    try {
        & "$($settings.PayaraDir)/bin/asadmin.bat" --host 127.0.0.1 --port 14848 stop-domain domain1
        if ($LASTEXITCODE -ne 0) { throw 'Payara stop failed; check whether it is running.' }
    } finally {
        Stop-LocalProcess 'consul' $settings.ConsulExe
    }
}
