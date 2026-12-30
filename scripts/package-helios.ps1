param([switch]$SkipBuild, [switch]$WithBaseDistributions)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
$downloads = Join-Path $projectRoot '.runtime/downloads'
New-Item -ItemType Directory -Force -Path $downloads | Out-Null
function Get-ReleaseArchive([string]$Name, [string]$Url, [string]$Hash) {
    $archive = Join-Path $downloads $Name
    if (-not (Test-Path -LiteralPath $archive)) {
        & curl.exe -fsSL --retry 2 --connect-timeout 20 --max-time 300 --output $archive $Url
        if ($LASTEXITCODE -ne 0) { throw "Download failed: $Name" }
    }
    if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ne $Hash) {
        throw "SHA-256 mismatch: $archive"
    }
    $archive
}
$muleArchive = & "$PSScriptRoot/prepare-mule.ps1"
$muleProject = Join-Path $projectRoot 'integration/mule-hr-bridge'
$baseArchives = @()
if ($WithBaseDistributions) {
    $baseArchives = @(
        (Get-ReleaseArchive 'payara-6.2025.11.zip' 'https://repo.maven.apache.org/maven2/fish/payara/distributions/payara/6.2025.11/payara-6.2025.11.zip' '4f8248f1fc2cedf14a829dbec73768bc824c2c418d60843c30a365a6ef76f486')
        (Get-ReleaseArchive 'consul_2.1.1_freebsd_amd64.zip' 'https://releases.hashicorp.com/consul/2.1.1/consul_2.1.1_freebsd_amd64.zip' '61b8db8226862f4aa0df8f9db188a9009ffffd078e91a9ae6a675ee6d728d3d4')
        (Get-ReleaseArchive 'haproxy-3.2.28.tar.gz' 'https://www.haproxy.org/download/3.2/src/haproxy-3.2.28.tar.gz' '56d08f65cfa756e95e8b64b76e28bdd5163c52d8a633dfa6a553f641e575698e')
        (Get-ReleaseArchive 'make-4.4.1.tar.gz' 'https://ftp.gnu.org/gnu/make/make-4.4.1.tar.gz' 'dd16fb1d67bfab79a72f5e8390735c49e3e8e70b4945a15ab1f81ddb78658fb3')
    )
}
if (-not $SkipBuild) {
    & "$projectRoot/mvnw.cmd" -B -ntp package
    if ($LASTEXITCODE -ne 0) { throw 'Maven build failed' }
    # Mule Kernel validates the application XML when it deploys. The build-time AST uses the Enterprise runtime.
    & "$projectRoot/mvnw.cmd" -B -ntp -f "$muleProject/pom.xml" '-DskipAST=true' package
    if ($LASTEXITCODE -ne 0) { throw 'Mule application build failed' }
}
$stagingParent = Join-Path $projectRoot ('.runtime/helios-package-' + [Guid]::NewGuid().ToString('N'))
$releaseName = 'soa4-soap2-helios'
$stage = Join-Path $stagingParent $releaseName
foreach ($folder in @('apps','distributions','tools/lib','docs')) { New-Item -ItemType Directory -Force -Path (Join-Path $stage $folder) | Out-Null }
Copy-Item -Path "$projectRoot/deployment/helios/*" -Destination $stage -Recurse -Force
Copy-Item -LiteralPath "$projectRoot/worker-ear/target/workers.ear" -Destination "$stage/apps/workers.ear"
Copy-Item -LiteralPath "$projectRoot/hr-service/target/hr-service.jar" -Destination "$stage/apps/hr-service.jar"
Copy-Item -LiteralPath "$muleProject/target/mule-hr-bridge-1.0.0-mule-application.jar" -Destination "$stage/apps/mule-hr-bridge.jar"
Copy-Item -LiteralPath "$muleProject/run.sh" -Destination "$stage/bin/run-mule.sh"
Copy-Item -LiteralPath "$muleProject/mule-jvm.args" -Destination "$stage/bin/mule-jvm.args"
Add-Type -AssemblyName System.IO.Compression.FileSystem
$mule = [IO.Compression.ZipFile]::OpenRead("$stage/apps/mule-hr-bridge.jar")
try {
    if (-not $mule.GetEntry('META-INF/mule-artifact/mule-artifact.json')) { throw 'The packaged Mule application is missing its deployment descriptor' }
} finally {
    $mule.Dispose()
}
$ear = [IO.Compression.ZipFile]::OpenRead("$stage/apps/workers.ear")
try {
    $drivers = @($ear.Entries | Where-Object FullName -Match '^lib/[^/]*postgresql-[0-9][^/]*\.jar$')
    if ($drivers.Count -ne 1) { throw 'Expected exactly one PostgreSQL driver in the built Worker EAR' }
    [IO.Compression.ZipFileExtensions]::ExtractToFile($drivers[0], "$stage/tools/lib/$($drivers[0].Name)")
} finally {
    $ear.Dispose()
}
New-Item -ItemType Directory -Force -Path "$stage/tools/src" | Out-Null
Copy-Item -LiteralPath "$projectRoot/common/src/main/java/ru/itmo/soa/common/Settings.java","$projectRoot/common/src/main/java/ru/itmo/soa/common/JdbcDatabase.java" -Destination "$stage/tools/src"
if ($baseArchives.Count) { Copy-Item -LiteralPath $baseArchives -Destination "$stage/distributions" }
Copy-Item -LiteralPath "$projectRoot/openapi.yaml","$projectRoot/internal-api.yaml" -Destination "$stage/docs"
# Mechanical encoding normalization ensures POSIX scripts work after SCP.
$utf8 = New-Object Text.UTF8Encoding($false)
Get-ChildItem -LiteralPath $stage -Recurse -File | Where-Object { $_.Extension -in @('.sh','.conf','.md','.java','.yaml','.args','.sha256') } | ForEach-Object {
    $content = [IO.File]::ReadAllText($_.FullName).Replace("`r`n","`n")
    [IO.File]::WriteAllText($_.FullName,$content,$utf8)
}
& javac.exe --release 17 -encoding UTF-8 -d "$stage/tools" "$stage/tools/DeployTool.java" "$stage/tools/src/Settings.java" "$stage/tools/src/JdbcDatabase.java"
if ($LASTEXITCODE -ne 0) { throw 'Deployment utility compilation failed' }
$manifest = Get-ChildItem -LiteralPath $stage -Recurse -File | Sort-Object FullName | ForEach-Object {
    $relative = $_.FullName.Substring($stage.Length + 1).Replace('\','/')
    # This file is intentionally editable before setup (JAVA_HOME / ports).
    if ($relative -ne 'config/helios.conf') { (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash.ToLowerInvariant() + '  ' + $relative }
}
[IO.File]::WriteAllText("$stage/SHA256SUMS",($manifest -join "`n") + "`n",$utf8)
New-Item -ItemType Directory -Force -Path "$projectRoot/dist" | Out-Null
$archivePath = Join-Path $projectRoot "dist/$releaseName.tar.gz"
& tar.exe -czf $archivePath -C $stagingParent $releaseName
if ($LASTEXITCODE -ne 0) { throw 'Archive creation failed' }
$hash = (Get-FileHash -LiteralPath $archivePath -Algorithm SHA256).Hash.ToLowerInvariant()
[IO.File]::WriteAllText("$archivePath.sha256","$hash  $releaseName.tar.gz`n",$utf8)
Copy-Item -LiteralPath $muleArchive -Destination "$projectRoot/dist" -Force
[IO.File]::WriteAllText("$projectRoot/.runtime/last-helios-stage.txt",$stage,$utf8)
Write-Host "Ready: $archivePath"
Write-Host "Mule distribution: dist/$(Split-Path -Leaf $muleArchive)"
Write-Host "SHA-256: $hash"
Write-Host "Staging directory: $stage"
