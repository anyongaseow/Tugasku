# Builds a signed release APK into dist/.
# On the first run it creates keystore/tugasku-release.jks; keytool asks for the password and your name.
# The password is typed here and passed to Gradle through environment variables for this process only.

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$jbr = "C:\Program Files\Android\Android Studio\jbr"
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = $jbr }
$keytool = Join-Path $env:JAVA_HOME "bin\keytool.exe"
$keystore = Join-Path $root "keystore\tugasku-release.jks"

if (-not (Test-Path $keystore)) {
    New-Item -ItemType Directory -Force (Split-Path $keystore) | Out-Null
    Write-Host "Membuat keystore baru. Simpan password ini baik-baik: tanpa keystore dan password-nya, update aplikasi tidak bisa ditandatangani lagi." -ForegroundColor Yellow
    & $keytool -genkeypair -v -keystore $keystore -alias tugasku -keyalg RSA -keysize 4096 -validity 10000
    if ($LASTEXITCODE -ne 0) { throw "keytool gagal membuat keystore." }
}

$secure = Read-Host "Password keystore" -AsSecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $env:TUGASKU_KEYSTORE_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    & .\gradlew.bat :app:assembleRelease --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Build release gagal." }
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    Remove-Item Env:TUGASKU_KEYSTORE_PASSWORD -ErrorAction SilentlyContinue
}

$apk = Join-Path $root "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $apk)) { throw "APK bertanda tangan tidak ditemukan; cek password keystore." }
New-Item -ItemType Directory -Force (Join-Path $root "dist") | Out-Null
$version = (Select-String -Path "app\build.gradle.kts" -Pattern 'versionName = "(.+)"').Matches[0].Groups[1].Value
$out = Join-Path $root "dist\Tugasku-$version-release.apk"
Copy-Item $apk $out -Force
Write-Host "Selesai: $out" -ForegroundColor Green
