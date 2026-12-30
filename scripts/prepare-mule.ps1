param([switch]$Install)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$runtime = Join-Path $projectRoot '.runtime'
New-Item -ItemType Directory -Force -Path $runtime | Out-Null
$version = '4.12.0'
$name = "mule-standalone-$version.tar.gz"
$archive = Join-Path $runtime $name
$hash = [IO.File]::ReadAllText("$projectRoot/deployment/helios/config/mule.sha256").Trim()
if (-not (Test-Path -LiteralPath $archive)) {
    $temporary = "$archive.$([Guid]::NewGuid().ToString('N')).part"
    $url = "https://repository.mulesoft.org/nexus/service/local/repositories/releases/content/org/mule/distributions/mule-standalone/$version/$name"
    try {
        & curl.exe -fsSL --retry 2 --connect-timeout 20 --max-time 900 --output $temporary $url
        if ($LASTEXITCODE -ne 0) { throw "Download failed: $url" }
        if ((Get-FileHash -LiteralPath $temporary -Algorithm SHA256).Hash -ne $hash) { throw "Checksum mismatch: $name" }
        Move-Item -LiteralPath $temporary -Destination $archive
    } finally {
        if (Test-Path -LiteralPath $temporary) { Remove-Item -LiteralPath $temporary }
    }
}
if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ne $hash) { throw "Checksum mismatch: $archive" }
if (-not $Install) { return $archive }

$homePath = Join-Path $runtime "mule-standalone-$version"
if (-not (Test-Path -LiteralPath "$homePath/conf/log4j2.xml")) {
    & tar.exe -xzf $archive -C $runtime
    if ($LASTEXITCODE -ne 0) { throw "Cannot extract Mule Kernel from $archive" }
}
return $homePath
