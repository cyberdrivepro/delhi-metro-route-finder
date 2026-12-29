$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$canonical = Join-Path $root "index.html"
$compat = Join-Path $root "delhi-metro-route-finder.html"
$androidAssets = Join-Path $root "android\app\src\main\assets"
$androidIndex = Join-Path $androidAssets "index.html"

if (-not (Test-Path $androidAssets)) {
  New-Item -ItemType Directory -Path $androidAssets -Force | Out-Null
}

Copy-Item -Path $canonical -Destination $compat -Force
Copy-Item -Path $canonical -Destination $androidIndex -Force

$h1 = (Get-FileHash $canonical -Algorithm SHA256).Hash
$h2 = (Get-FileHash $compat -Algorithm SHA256).Hash
$h3 = (Get-FileHash $androidIndex -Algorithm SHA256).Hash

if ($h1 -ne $h2 -or $h1 -ne $h3) {
  throw "Hash mismatch after sync!"
}
Write-Host "Synced all 3 entrypoints (SHA256: $h1)"
