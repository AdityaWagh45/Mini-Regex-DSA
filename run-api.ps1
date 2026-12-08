$ErrorActionPreference = "Stop"

& (Join-Path $PSScriptRoot "build.ps1")
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

Write-Host "Starting Mini-Regex API on http://localhost:8080"
Write-Host "Press Ctrl+C to stop."
& java --add-modules jdk.httpserver -cp (Join-Path $PSScriptRoot "out") server.ApiServer
exit $LASTEXITCODE
