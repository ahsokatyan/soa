param([switch]$MavenOnly)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$runtimeDir = Join-Path $projectRoot '.runtime'
$downloadsDir = Join-Path $runtimeDir 'downloads'
New-Item -ItemType Directory -Force -Path $downloadsDir | Out-Null
function Get-Distribution($Name, $Url, $Directory, $Algorithm = 'SHA1', $ChecksumUrl = "$Url.sha1") {
    $archive = Join-Path $downloadsDir $Name
    $installation = Join-Path $runtimeDir $Directory
    if ((Test-Path -LiteralPath $archive) -and (Test-Path -LiteralPath $installation)) { return }
    if (-not (Test-Path -LiteralPath $archive)) {
        & curl.exe --fail --location --retry 2 --connect-timeout 20 --max-time 900 --output $archive $Url
        if ($LASTEXITCODE -ne 0) { throw "Download failed: $Url" }
    }
    $checksum = (& curl.exe --fail --location --silent --show-error --connect-timeout 20 --max-time 60 $ChecksumUrl) -join "`n"
    if ($LASTEXITCODE -ne 0) { throw "Cannot download checksum for $Name" }
    if ($Algorithm -eq 'SHA256') {
        $expected = [regex]::Match($checksum, "(?m)^([a-fA-F0-9]{64})\s+\*?$([regex]::Escape($Name))\s*$").Groups[1].Value
    } else {
        $expected = [regex]::Match($checksum, '[a-fA-F0-9]{40}').Value
    }
    if (-not $expected -or (Get-FileHash -LiteralPath $archive -Algorithm $Algorithm).Hash -ne $expected) { throw "Checksum mismatch: $archive. Remove the incomplete archive and retry." }
    if ($Directory -like 'consul-*') {
        Expand-Archive -LiteralPath $archive -DestinationPath $installation -Force
    } elseif (-not (Test-Path -LiteralPath $installation)) {
        Expand-Archive -LiteralPath $archive -DestinationPath $runtimeDir
    }
}
Get-Distribution 'apache-maven-3.9.11-bin.zip' 'https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.11/apache-maven-3.9.11-bin.zip' 'apache-maven-3.9.11'
if (-not $MavenOnly) {
    Get-Distribution 'payara-6.2025.11.zip' 'https://repo.maven.apache.org/maven2/fish/payara/distributions/payara/6.2025.11/payara-6.2025.11.zip' 'payara6'
    $consulVersion = '2.1.1'
    $consulRelease = "https://releases.hashicorp.com/consul/$consulVersion"
    $consulArchive = "consul_${consulVersion}_windows_amd64.zip"
    Get-Distribution $consulArchive "$consulRelease/$consulArchive" "consul-$consulVersion" SHA256 "$consulRelease/consul_${consulVersion}_SHA256SUMS"
}
