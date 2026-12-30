param([switch]$SkipBuild, [switch]$ClientOnly, [string]$MuleJavaHome = $env:SOA_MULE_JAVA_HOME)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'local-env.ps1')
Set-Location -LiteralPath $projectRoot
$muleProject = Join-Path $projectRoot 'integration/mule-hr-bridge'
if (-not $SkipBuild) { & "$projectRoot/mvnw.cmd" -B -ntp package; if ($LASTEXITCODE -ne 0) { throw 'Build failed' } }
$asadmin = Join-Path $settings.PayaraDir 'bin/asadmin.bat'
$adminArguments = @('--host','127.0.0.1','--port','14848')
function Assert-FreePort([int]$Port) {
    $probe = New-Object Net.Sockets.TcpClient
    try {
        try { $probe.Connect('127.0.0.1',$Port) } catch [Net.Sockets.SocketException] {}
        if ($probe.Connected) { throw "Local port $Port is already in use. Stop the local servers first." }
    } finally { $probe.Dispose() }
}
function Wait-LocalService([string]$Url) {
    $tls = @()
    if ($Url.StartsWith('https://')) { $tls = @('--cacert', "$runtimeDir/certs/localhost.crt") }
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        & curl.exe --noproxy '*' --silent --fail @tls --connect-timeout 1 --max-time 2 --output NUL $Url
        if ($LASTEXITCODE -eq 0) { return }
        Start-Sleep -Milliseconds 500
    }
    throw "Service did not become ready: $Url. Check .runtime/logs and Payara server.log."
}

Assert-FreePort $settings.ClientPort
if (-not $ClientOnly) {
    Assert-FreePort 14848
    Assert-FreePort $settings.WorkerPort
    Assert-FreePort $settings.ConsulPort
    Assert-FreePort $mulePort
    if (-not $MuleJavaHome) { $MuleJavaHome = $env:JAVA_HOME }
    $muleJava = Join-Path $MuleJavaHome 'bin/java.exe'
    $javaRelease = Join-Path $MuleJavaHome 'release'
    if (-not (Test-Path -LiteralPath $muleJava) -or -not (Test-Path -LiteralPath $javaRelease) -or
        (Get-Content -LiteralPath $javaRelease -Raw) -notmatch '(?m)^JAVA_VERSION="17(?:\.|"|-)') {
        throw 'Set -MuleJavaHome to a JDK 17 installation or use JDK 17 on PATH.'
    }
    $muleHome = & "$PSScriptRoot/prepare-mule.ps1" -Install
    if (-not $SkipBuild) {
        & "$projectRoot/mvnw.cmd" -B -ntp -f "$muleProject/pom.xml" '-DskipAST=true' package
        if ($LASTEXITCODE -ne 0) { throw 'Mule application build failed' }
    }
    $muleApps = Join-Path $muleHome 'apps'
    New-Item -ItemType Directory -Force -Path $muleApps | Out-Null
    Copy-Item -LiteralPath "$muleProject/target/mule-hr-bridge-1.0.0-mule-application.jar" -Destination "$muleApps/mule-hr-bridge.jar" -Force
    $consulArguments = @('agent','-dev','-bind=127.0.0.1','-client=127.0.0.1',"-http-port=$($settings.ConsulPort)")
    $consul = Start-Process -FilePath $settings.ConsulExe -ArgumentList $consulArguments -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput "$runtimeDir/logs/consul.out.log" -RedirectStandardError "$runtimeDir/logs/consul.err.log"
    [IO.File]::WriteAllText("$runtimeDir/config/consul.pid",[string]$consul.Id)
    Wait-LocalService "$env:SOA_CONSUL_URL/v1/agent/self"

    # Register a fresh deployment after startup. Even an inactive old deployment
    # can make Payara open JARs while booting on Windows.
    $domainFile = Join-Path $settings.PayaraDir 'glassfish/domains/domain1/config/domain.xml'
    [xml]$domain = Get-Content -LiteralPath $domainFile -Raw
    Copy-Item -LiteralPath $domainFile -Destination "$runtimeDir/config/domain.before-deploy.xml" -Force
    foreach ($node in $domain.SelectNodes('/domain/servers/server/application-ref[@ref="workers"] | /domain/applications/application[@name="workers"]')) { $null = $node.ParentNode.RemoveChild($node) }
    $xmlSettings = New-Object System.Xml.XmlWriterSettings
    $xmlSettings.Encoding = New-Object System.Text.UTF8Encoding($false)
    $xmlSettings.Indent = $true
    $xmlWriter = [System.Xml.XmlWriter]::Create($domainFile,$xmlSettings)
    try { $domain.Save($xmlWriter) } finally { $xmlWriter.Dispose() }
    $oldDeployment = [IO.Path]::GetFullPath((Join-Path $settings.PayaraDir 'glassfish/domains/domain1/applications/workers'))
    $backupDir = [IO.Path]::GetFullPath((Join-Path $runtimeDir ('deployment-backups/workers-' + [DateTime]::Now.ToString('yyyyMMdd-HHmmss') + '-' + [Guid]::NewGuid().ToString('N').Substring(0,8))))
    $allowedPrefix = [IO.Path]::GetFullPath($runtimeDir).TrimEnd('\') + '\'
    if (-not $oldDeployment.StartsWith($allowedPrefix,[StringComparison]::OrdinalIgnoreCase) -or -not $backupDir.StartsWith($allowedPrefix,[StringComparison]::OrdinalIgnoreCase)) { throw 'Deployment paths must stay inside .runtime.' }
    if (Test-Path -LiteralPath $oldDeployment) {
        New-Item -ItemType Directory -Force -Path (Split-Path -Parent $backupDir) | Out-Null
        Move-Item -LiteralPath $oldDeployment -Destination $backupDir
        Write-Host "Previous generated deployment saved to $backupDir"
    }
    & $asadmin @adminArguments start-domain domain1
    if ($LASTEXITCODE -ne 0) { throw 'Payara could not start. If already running, stop it with stop-local.ps1 before rebuilding.' }
    & $asadmin @adminArguments deploy --force=true --name workers "$projectRoot/worker-ear/target/workers.ear"
    if ($LASTEXITCODE -ne 0) { throw 'Worker deployment failed. Check Payara server.log.' }
    $muleArguments = @("-Dmule.home=$muleHome", "-Dmule.base=$muleHome", "-Dworker.bridge.port=$mulePort",
        "-Dworker.consul.port=$($settings.ConsulPort)", '--module-path', "$muleHome/lib/boot", "@$muleProject/mule-jvm.args") |
        ForEach-Object { '"' + $_ + '"' }
    $mule = Start-Process -FilePath $muleJava -ArgumentList $muleArguments -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput "$runtimeDir/logs/mule.out.log" -RedirectStandardError "$runtimeDir/logs/mule.err.log"
    [IO.File]::WriteAllText("$runtimeDir/config/mule.pid",[string]$mule.Id)
    Wait-LocalService "http://127.0.0.1:$mulePort/healthz"
}
$appsDir = Join-Path $runtimeDir 'apps'
New-Item -ItemType Directory -Force -Path $appsDir | Out-Null
$jar = Join-Path $appsDir 'hr-service.jar'
Copy-Item -LiteralPath "$projectRoot/hr-service/target/hr-service.jar" -Destination $jar -Force
$arguments = @('-Xms64m','-Xmx384m','-jar',$jar)
# Start-Process needs explicitly quoted arguments for paths containing spaces.
$quotedArguments = $arguments | ForEach-Object { '"' + $_ + '"' }
$process = Start-Process -FilePath $java -ArgumentList $quotedArguments -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput "$runtimeDir/logs/hr.out.log" -RedirectStandardError "$runtimeDir/logs/hr.err.log"
[IO.File]::WriteAllText("$runtimeDir/config/hr.pid",[string]$process.Id)
Wait-LocalService "https://localhost:$($settings.ClientPort)/api/workers?size=1"
Write-Host "Spring Boot HR process $($process.Id) ready. Client: https://localhost:$($settings.ClientPort)/"
Write-Host "Worker: $env:SOA_WORKER_URL/workers"
Write-Host 'Check logs and run scripts/verify-local.ps1 after startup.'
