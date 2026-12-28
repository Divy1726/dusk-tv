$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$b="$env:ANDROID_HOME\build-tools\35.0.0"
$sdk="$env:ANDROID_HOME\platforms\android-35\android.jar"
$w="build"
New-Item -ItemType Directory -Force "$w/classes" | Out-Null
$ks = "C:\Users\sutha\Documents\Codex\2026-12-27\bro\work\build\key.jks"
if (!(Test-Path $ks)) {
  $ks = "$w/key.jks"
  if (!(Test-Path $ks)) { keytool -genkeypair -alias local -keystore $ks -storepass android -keypass android -keyalg RSA -validity 10000 -dname "CN=Dusk Local Debug" }
}
& "$b\aapt.exe" package -f -M AndroidManifest.xml -S res -I $sdk -F "$w/base.apk"
javac -encoding UTF-8 --release 8 -classpath $sdk -d "$w/classes" Music.java
jar cf "$w/app.jar" -C "$w/classes" .
& "$b\d8.bat" --min-api 24 --lib $sdk --output $w "$w/app.jar"
Push-Location $w
& "$b\aapt.exe" add base.apk classes.dex
& "$b\zipalign.exe" -f 4 base.apk aligned.apk
& "$b\apksigner.bat" sign --v4-signing-enabled false --ks $ks --ks-pass pass:android --out DuskMusic-local.apk aligned.apk
Pop-Location
