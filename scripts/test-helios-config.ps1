param(
    [string]$JavaHome = '',
    [string]$ConsulBin = 'consul',
    [string]$PostgresBin = '/usr/lib/postgresql/14/bin',
    [string]$Distribution = 'Ubuntu-22.04'
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
if (-not (Test-Path -LiteralPath 'dist/soa4-soap2-helios.tar.gz')) {
    throw 'Build dist/soa4-soap2-helios.tar.gz with scripts/package-helios.ps1 first.'
}
$testFile = '.runtime/test-helios-config.sh'
New-Item -ItemType Directory -Force -Path '.runtime' | Out-Null
$testSource = [IO.File]::ReadAllText("$PSScriptRoot/test-helios-config.sh").Replace("`r`n", "`n")
[IO.File]::WriteAllText((Join-Path $projectRoot $testFile), $testSource, [Text.UTF8Encoding]::new($false))
$arguments = @('--distribution',$Distribution,'--exec','sh',$testFile,$PostgresBin,$ConsulBin)
if ($JavaHome) { $arguments += $JavaHome }
& wsl.exe @arguments
if ($LASTEXITCODE -ne 0) { throw 'Local Helios deployment verification failed.' }
