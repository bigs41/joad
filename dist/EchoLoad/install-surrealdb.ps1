param([string]$InstallDirectory = (Join-Path $env:USERPROFILE '.echoload\tools'))
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$version = '3.3.0'
$sha256 = '3e5e9d363a352be81f5a983d53f0bc0cd77a90e305f01e2fed929987cf79735c'
$url = "https://github.com/surrealdb/surrealdb/releases/download/v$version/surreal-v$version.windows-amd64.exe"
New-Item -ItemType Directory -Path $InstallDirectory -Force | Out-Null
$target = Join-Path $InstallDirectory 'surreal.exe'
if ((Test-Path -LiteralPath $target) -and ((Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash.ToLowerInvariant() -eq $sha256)) {
    Write-Output "SurrealDB $version is already installed at $target"
    exit 0
}
$temporary = Join-Path $InstallDirectory ('surreal-' + [guid]::NewGuid().ToString('N') + '.download')
try {
    Write-Output "Downloading SurrealDB $version from the official GitHub release..."
    & curl.exe --fail --location --silent --show-error --max-time 600 --output $temporary $url
    if ($LASTEXITCODE -ne 0) { throw 'SurrealDB download failed' }
    if ((Get-FileHash -LiteralPath $temporary -Algorithm SHA256).Hash.ToLowerInvariant() -ne $sha256) {
        throw 'SurrealDB checksum verification failed'
    }
    Move-Item -LiteralPath $temporary -Destination $target -Force
    & $target version
    Write-Output "Installed at $target. EchoLoad starts the local persistent database when it needs history."
} finally {
    if (Test-Path -LiteralPath $temporary) { Remove-Item -LiteralPath $temporary }
}
