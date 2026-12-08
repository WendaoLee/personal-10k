$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
$port = if ($env:PORT) { $env:PORT } else { "4318" }
Write-Host "Starting personal-10k at http://127.0.0.1:$port ..."
bun src/server.ts
