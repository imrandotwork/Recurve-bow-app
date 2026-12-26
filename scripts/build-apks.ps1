<#
.SYNOPSIS
  Automated build script for Recurve Scorebook (Windows PowerShell).
.DESCRIPTION
  Validates the source HTML webapp and Android resources, then builds debug/release APKs
  (and optional Play Store App Bundle) and stages them under dist\.
.EXAMPLE
  .\scripts\build-apks.ps1 -Target debug
  .\scripts\build-apks.ps1 -Target release -Bundle
  .\scripts\build-apks.ps1 -Target all -RunTests
#>
[CmdletBinding()]
param(
  [ValidateSet("debug", "release", "all")]
  [string]$Target = "all",
  [switch]$Bundle,
  [switch]$RunTests,
  [switch]$Clean,
  [switch]$EmbedInAssets
)

$ErrorActionPreference = "Stop"
$RootDir = Split-Path -Parent $PSScriptRoot
Set-Location $RootDir

Write-Host "==> Step 1: Checking toolchain prerequisites"
if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
  throw "java not found on PATH. Install JDK 17 or newer."
}
if (-not $env:ANDROID_SDK_ROOT -and -not $env:ANDROID_HOME) {
  Write-Warning "Neither ANDROID_SDK_ROOT nor ANDROID_HOME is set. Ensure your Android SDK is configured."
}

$Gradle = if (Test-Path ".\gradlew.bat") { ".\gradlew.bat" } else { "gradle" }

Write-Host "==> Step 2: Validating webapp assets and bundled resources"
$WebappSrc = "public\assets\aistudio\Recurve_Scorebook__3__63949b01.html"
if (-not (Test-Path $WebappSrc) -or (Get-Item $WebappSrc).Length -eq 0) {
  throw "Source HTML webapp not found or empty: $WebappSrc"
}
$StageDir = "build\webapp-dist"
New-Item -ItemType Directory -Force -Path $StageDir | Out-Null
Copy-Item -Force $WebappSrc "$StageDir\index.html"
$HtmlHash = (Get-FileHash -Algorithm SHA256 "$StageDir\index.html").Hash.ToLower()
Write-Host "    Staged: $StageDir\index.html (SHA256: $HtmlHash)"

if ($EmbedInAssets) {
  $AssetDir = "app\src\main\assets\webapp"
  New-Item -ItemType Directory -Force -Path $AssetDir | Out-Null
  Copy-Item -Force "$StageDir\index.html" "$AssetDir\index.html"
  Write-Host "    Embedded copy written to: $AssetDir\index.html"
}

$RequiredFiles = @(
  "app\src\main\res\font\lora.ttf",
  "app\src\main\res\font\plus_jakarta_sans.ttf",
  "app\src\main\res\drawable\ic_launcher_background.xml",
  "app\src\main\res\drawable\ic_launcher_foreground.xml",
  "app\src\main\res\mipmap-xxxhdpi\ic_launcher.png",
  "app\src\main\res\mipmap-xxxhdpi\ic_launcher_round.png",
  "app\google-services.json",
  "app\src\main\res\values\firebase_applet_config.xml"
)
foreach ($File in $RequiredFiles) {
  if (-not (Test-Path $File) -or (Get-Item $File).Length -eq 0) {
    throw "Missing or empty required file: $File"
  }
}

if ($Clean) {
  Write-Host "==> Running Gradle clean"
  & $Gradle clean
  if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

if ($RunTests) {
  Write-Host "==> Running unit tests"
  & $Gradle :app:testDebugUnitTest
  if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

$DistDir = "dist"
New-Item -ItemType Directory -Force -Path $DistDir | Out-Null
$SumsPath = Join-Path $DistDir "SHA256SUMS.txt"
"" | Set-Content -Path $SumsPath -NoNewline

function Write-Artifact([string]$Source, [string]$Dest) {
  Copy-Item -Force $Source $Dest
  $Hash = (Get-FileHash -Algorithm SHA256 $Dest).Hash.ToLower()
  $Line = "$Hash  $Dest"
  Add-Content -Path $SumsPath -Value $Line
  Write-Host "    Output: $Dest (SHA256: $Hash)"
}

if ($Target -eq "debug" -or $Target -eq "all") {
  if (-not (Test-Path "debug.keystore") -and (Test-Path "debug.keystore.base64")) {
    Write-Host "==> Restoring debug.keystore from debug.keystore.base64"
    $Bytes = [Convert]::FromBase64String((Get-Content -Raw "debug.keystore.base64"))
    [IO.File]::WriteAllBytes((Join-Path $RootDir "debug.keystore"), $Bytes)
  }
  Write-Host "==> Building debug APK (:app:assembleDebug)"
  & $Gradle :app:assembleDebug
  if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
  Write-Artifact "app\build\outputs\apk\debug\app-debug.apk" "$DistDir\RecurveScorebook-debug.apk"
}

if ($Target -eq "release" -or $Target -eq "all") {
  $KeystorePath = if ($env:KEYSTORE_PATH) { $env:KEYSTORE_PATH } else { Join-Path $RootDir "my-upload-key.jks" }
  $CanSign = (Test-Path $KeystorePath) -and $env:STORE_PASSWORD -and $env:KEY_PASSWORD
  if ($CanSign) {
    Write-Host "==> Building signed release APK (:app:assembleRelease)"
    & $Gradle :app:assembleRelease
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    Write-Artifact "app\build\outputs\apk\release\app-release.apk" "$DistDir\RecurveScorebook-release.apk"

    if ($Bundle) {
      Write-Host "==> Building signed release App Bundle (:app:bundleRelease)"
      & $Gradle :app:bundleRelease
      if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
      Write-Artifact "app\build\outputs\bundle\release\app-release.aab" "$DistDir\RecurveScorebook-release.aab"
    }
  } elseif ($Target -eq "release") {
    throw @"
Release signing credentials are not configured.
Set environment variables before running:
  `$env:KEYSTORE_PATH = "`$PWD\my-upload-key.jks"
  `$env:STORE_PASSWORD = "<your-store-password>"
  `$env:KEY_PASSWORD = "<your-key-password>"
"@
  } else {
    Write-Host "==> Skipping release APK (set KEYSTORE_PATH, STORE_PASSWORD, and KEY_PASSWORD to build release)."
  }
}

Write-Host "`n==> Build complete. Artifacts staged in $DistDir\"
Get-ChildItem $DistDir | Format-Table Name, Length, LastWriteTime
