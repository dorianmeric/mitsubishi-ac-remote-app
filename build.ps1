<#
.SYNOPSIS
    Builds the MitsuAC-Remote release APK and copies it to .\BUILD\.

.DESCRIPTION
    Resolves JDK + Android SDK, creates a local release keystore on first use, runs the
    Gradle wrapper, then drops the signed APK into .\BUILD\MitsuAC-Remote-release.apk.
    BUILD\ and keystore\ are git-ignored. Every command is echoed (prefixed with '>').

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

function Ensure-ReleaseKeystore {
    $propertiesPath = Join-Path $root 'keystore.properties'
    $keystoreDir = Join-Path $root 'keystore'
    $keystorePath = Join-Path $keystoreDir 'release.jks'

    if ((Test-Path $propertiesPath) -and (Test-Path $keystorePath)) {
        Write-Host "Keystore : $keystorePath (reused)"
        return
    }

    $keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
    if (-not (Test-Path $keytool)) { throw "keytool not found at $keytool" }

    Write-CommandLine ('New-Item -ItemType Directory -Force -Path ' + (Format-Argument $keystoreDir))
    New-Item -ItemType Directory -Force -Path $keystoreDir | Out-Null

    $storePass = [guid]::NewGuid().ToString('N')
    $alias = 'mitsuac-release'
    $keytoolArgs = @(
        '-genkeypair', '-v',
        '-keystore', $keystorePath,
        '-storetype', 'PKCS12',
        '-keyalg', 'RSA',
        '-keysize', '2048',
        '-validity', '10000',
        '-alias', $alias,
        '-storepass', $storePass,
        '-keypass', $storePass,
        '-dname', 'CN=MitsuAC-Remote, OU=Release, O=Local, L=Local, ST=Local, C=US'
    )

    # Echo the command, but redact the password.
    $rendered = (@($keytool) + $keytoolArgs | ForEach-Object { Format-Argument $_ }) -join ' '
    Write-CommandLine ($rendered -replace [regex]::Escape($storePass), '****')
    & $keytool @keytoolArgs | Out-Host
    if ($LASTEXITCODE -ne 0) { throw "keytool failed (exit $LASTEXITCODE)" }

    Write-CommandLine "Set-Content -Path $propertiesPath -Value <storeFile, storePassword, keyAlias, keyPassword>"
    Set-Content -LiteralPath $propertiesPath -Encoding ASCII -Value @(
        'storeFile=keystore/release.jks',
        "storePassword=$storePass",
        "keyAlias=$alias",
        "keyPassword=$storePass"
    )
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

    Ensure-ReleaseKeystore

    Push-Location $root
    try {
        if ($Clean) {
            $exitCode = Invoke-External -FilePath $gradle -Arguments @('clean', '--console=plain')
            if ($exitCode -ne 0) { throw "gradlew clean failed (exit $exitCode)" }
        }
        $exitCode = Invoke-External -FilePath $gradle -Arguments @(':app:assembleRelease', '--console=plain')
        if ($exitCode -ne 0) { throw "gradlew assembleRelease failed (exit $exitCode)" }
    } finally {
        Pop-Location
    }

    $apkDir = Join-Path $root 'app\build\outputs\apk\release'
    $apk = Get-ChildItem $apkDir -Filter '*.apk' -File -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notlike '*unsigned*' } |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1
    if (-not $apk) {
        $unsigned = Get-ChildItem $apkDir -Filter '*unsigned*.apk' -File -ErrorAction SilentlyContinue
        if ($unsigned) {
            throw 'Release APK is unsigned; check keystore.properties and the release signingConfig.'
        }
        throw "No release APK produced in $apkDir"
    }

    Write-CommandLine ('New-Item -ItemType Directory -Force -Path ' + (Format-Argument $outDir))
    New-Item -ItemType Directory -Force -Path $outDir | Out-Null

    $destination = Join-Path $outDir 'MitsuAC-Remote-release.apk'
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