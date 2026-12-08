$ErrorActionPreference = "Stop"

& (Join-Path $PSScriptRoot "build.ps1")
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

& java -cp (Join-Path $PSScriptRoot "out") miniregex.RegexTest $args
exit $LASTEXITCODE
