<#
.SYNOPSIS
    Builds the MitsuAC-Remote debug APK and copies it to .\BUILD\\.

.DESCRIPTION
    Resolves JDK + Android SDK, runs the Gradle wrapper, then drops the APK into
    .\BUILD\MitsuAC-Remote-debug.apk. BUILD\ is git-ignored.
    Every command that is executed is echoed to the console (prefixed with '>').

.PARAMETER Clean
    Run 'gradlew clean' first.

.EXAMPLE
    .\build.ps1
    .\build.ps1 -Clean
#>
[CmdletBinding()]
param(
    [switch]$Clean
)

$ErrorActionPreference = 'Stop'

$root = $PSScriptRoot
if (-not $root) { $root = (Get-Location).Path }
$outDir = Join-Path $root 'BUILD'
$gradle = Join-Path $root 'gradlew.bat'

function Format-Argument {
    param([string]$Value)
    if ($Value -match '[\s"]') { return '"' + ($Value -replace '"', '\"') + '"' }
    return $Value
}

function Write-CommandLine {
    param([string]$CommandLine)
    Write-Host "> $CommandLine" -ForegroundColor Cyan
}

function Invoke-External {
    param(
        [Parameter(Mandatory)][string]$FilePath,
        [Parameter(Mandatory)][string[]]$Arguments
    )
    $rendered = (@($FilePath) + $Arguments | ForEach-Object { Format-Argument $_ }) -join ' '
    Write-CommandLine $rendered
    & $FilePath @Arguments | Out-Host
    return $LASTEXITCODE
}

function Resolve-JavaHome {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
        return $env:JAVA_HOME
    }
    $candidates = @(
        'C:\Program Files\Java\jdk-21',
        'C:\Program Files\Java\jdk-17',
        (Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'),
        'C:\P\Android Studio\jbr'
    )
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path (Join-Path $candidate 'bin\java.exe'))) { return $candidate }
    }
    return $null
}

function Resolve-AndroidSdk {
    if ($env:ANDROID_HOME -and (Test-Path (Join-Path $env:ANDROID_HOME 'platforms'))) {
        return $env:ANDROID_HOME
    }
    if ($env:ANDROID_SDK_ROOT -and (Test-Path (Join-Path $env:ANDROID_SDK_ROOT 'platforms'))) {
        return $env:ANDROID_SDK_ROOT
    }
    $localProperties = Join-Path $root 'local.properties'
    if (Test-Path $localProperties) {
        $line = Get-Content $localProperties |
            Where-Object { $_ -match '^sdk\.dir=' } |
            Select-Object -First 1
        if ($line) {
            # local.properties escaping: C\:\\P\\Android-CLI -> C:\P\Android-CLI
            $value = $line.Substring('sdk.dir='.Length).Trim()
            $value = $value.Replace('\:', ':').Replace('\\', '\')
            if (Test-Path $value) { return $value }
        }
    }
    if (Test-Path 'C:\P\Android-CLI\platforms') { return 'C:\P\Android-CLI' }
    return $null
}

try {
    if (-not (Test-Path $gradle)) { throw "Gradle wrapper not found at $gradle" }

    $javaHome = Resolve-JavaHome
    if (-not $javaHome) { throw 'No JDK found. Set JAVA_HOME (JDK 17+).' }
    $env:JAVA_HOME = $javaHome

    $androidSdk = Resolve-AndroidSdk
    if (-not $androidSdk) {
        throw 'No Android SDK found. Set ANDROID_HOME or sdk.dir in local.properties.'
    }
    $env:ANDROID_HOME = $androidSdk
    $env:ANDROID_SDK_ROOT = $androidSdk

    Write-Host "JDK      : $env:JAVA_HOME"
    Write-Host "Android  : $env:ANDROID_HOME"

    Push-Location $root
    try {
        if ($Clean) {
            $exitCode = Invoke-External -FilePath $gradle -Arguments @('clean', '--console=plain')
            if ($exitCode -ne 0) { throw "gradlew clean failed (exit $exitCode)" }
        }
        $exitCode = Invoke-External -FilePath $gradle -Arguments @(':app:assembleDebug', '--console=plain')
        if ($exitCode -ne 0) { throw "gradlew assembleDebug failed (exit $exitCode)" }
    } finally {
        Pop-Location
    }

    $apkDir = Join-Path $root 'app\build\outputs\apk\debug'
    $apk = Get-ChildItem $apkDir -Filter '*.apk' -File -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1
    if (-not $apk) { throw "No APK produced in $apkDir" }

    Write-CommandLine ('New-Item -ItemType Directory -Force -Path ' + (Format-Argument $outDir))
    New-Item -ItemType Directory -Force -Path $outDir | Out-Null

    $destination = Join-Path $outDir 'MitsuAC-Remote-debug.apk'
    Write-CommandLine ('Copy-Item -LiteralPath ' + (Format-Argument $apk.FullName) +
        ' -Destination ' + (Format-Argument $destination) + ' -Force')
    Copy-Item -LiteralPath $apk.FullName -Destination $destination -Force

    $sizeMb = [math]::Round((Get-Item $destination).Length / 1MB, 1)
    Write-Host ""
    Write-Host "APK      : $destination ($sizeMb MB)"
} catch {
    Write-Host "BUILD FAILED: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}

exit 0
