$ErrorActionPreference = 'Stop'

$javaHomes = @($env:JAVA_HOME)
$javac = Get-Command javac.exe -ErrorAction SilentlyContinue
if ($javac) {
    $javaHomes += Split-Path (Split-Path $javac.Source -Parent) -Parent
}
foreach ($root in @(
    "$env:ProgramFiles\Java",
    "$env:ProgramFiles\Eclipse Adoptium",
    "$env:ProgramFiles\Microsoft",
    "$env:USERPROFILE\.jdks",
    (Join-Path $PSScriptRoot '..\tools')
)) {
    if (Test-Path -LiteralPath $root) {
        $javaHomes += Get-ChildItem -LiteralPath $root -Directory | Select-Object -ExpandProperty FullName
    }
}

$jdkHome = $null
foreach ($homePath in ($javaHomes | Select-Object -Unique)) {
    if (-not $homePath) { continue }
    $compiler = Join-Path $homePath 'bin\javac.exe'
    if (-not (Test-Path -LiteralPath $compiler)) { continue }
    $version = & $compiler -version 2>&1
    if ($LASTEXITCODE -eq 0 -and "$version" -match '^javac (\d+)' -and [int]$Matches[1] -ge 17) {
        $jdkHome = $homePath
        break
    }
}

if (-not $jdkHome) {
    Write-Host 'EchoLoad requires a JDK 17 or newer (a Java 8 JRE is not sufficient).' -ForegroundColor Red
    Write-Host 'Install a JDK, set JAVA_HOME to its installation directory, then rerun this script.'
    Write-Host 'For example: winget install --id EclipseAdoptium.Temurin.17.JDK --exact'
    exit 1
}

$previousJavaHome = $env:JAVA_HOME
$previousPath = $env:PATH
$exitCode = 1
Push-Location -LiteralPath $PSScriptRoot
try {
    $env:JAVA_HOME = $jdkHome
    $env:PATH = "$jdkHome\bin;$env:PATH"
    Write-Host "Using JDK: $jdkHome"
    Write-Host 'Building and starting EchoLoad in development mode...'
    & (Join-Path $PSScriptRoot 'mvnw.bat') compile javafx:run @args
    $exitCode = $LASTEXITCODE
}
finally {
    $env:JAVA_HOME = $previousJavaHome
    $env:PATH = $previousPath
    Pop-Location
}

exit $exitCode
