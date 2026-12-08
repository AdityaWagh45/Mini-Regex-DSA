$ErrorActionPreference = "Stop"

$root = $PSScriptRoot
$out = Join-Path $root "out"
New-Item -ItemType Directory -Force -Path $out | Out-Null

$sources = @(
    Get-ChildItem -Path (Join-Path $root "src"), (Join-Path $root "test") `
        -Recurse -Filter *.java |
    Select-Object -ExpandProperty FullName
)

if ($sources.Count -eq 0) {
    throw "No Java source files found."
}

& javac --add-modules jdk.httpserver -d $out $sources
if ($LASTEXITCODE -ne 0) {
    throw "javac failed with exit code $LASTEXITCODE"
}

Write-Host "Build OK -> $out"
