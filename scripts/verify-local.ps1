$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'local-env.ps1')
Set-Location -LiteralPath $projectRoot
& "$projectRoot/mvnw.cmd" -B -ntp verify -Pintegration "-Dworker.url=$env:SOA_WORKER_URL" "-Dhr.url=https://localhost:$($settings.ClientPort)/api" "-Dtest.truststore=$env:SOA_TRUSTSTORE"
if ($LASTEXITCODE -ne 0) { throw 'Verification failed. See verification/target/failsafe-reports.' }
