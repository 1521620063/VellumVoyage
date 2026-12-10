# 云笺渡 APK 构建脚本（不依赖 Gradle daemon，直接用 Android SDK 命令行工具）
# 用法: pwsh -File build-apk.ps1

$ErrorActionPreference = "Stop"

$Sdk    = "C:\Users\han\AppData\Local\Android\Sdk"
$Bt     = Join-Path $Sdk "build-tools\35.0.0"
$Jar    = Join-Path $Sdk "platforms\android-35\android.jar"
$JavaHome = "C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot"
$env:JAVA_HOME = $JavaHome
$env:Path = "$JavaHome\bin;" + $env:Path

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$Proj = Join-Path $Root "app\src\main"
$Out  = Join-Path $Root "build-manual"
$Gen  = Join-Path $Out "gen"
$Cls  = Join-Path $Out "classes"
$Dex  = Join-Path $Out "dex"

if (Test-Path $Out) { Remove-Item $Out -Recurse -Force }
New-Item -ItemType Directory -Force -Path $Gen, $Cls, $Dex, (Join-Path $Out "res") | Out-Null

Write-Host "1/6 编译资源 (aapt2 compile)"
& "$Bt\aapt2.exe" compile --dir (Join-Path $Proj "res") -o (Join-Path $Out "res.zip")
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile 失败" }

Write-Host "2/6 链接资源并生成 R.java (aapt2 link)"
& "$Bt\aapt2.exe" link -o (Join-Path $Out "base.apk") `
    -I $Jar `
    --manifest (Join-Path $Proj "AndroidManifest.xml") `
    -R (Join-Path $Out "res.zip") `
    --java $Gen `
    --min-sdk-version 26 --target-sdk-version 35 `
    --version-code 1 --version-name "1.0" `
    --auto-add-overlay
if ($LASTEXITCODE -ne 0) { throw "aapt2 link 失败" }

Write-Host "3/6 编译 Java"
$sources = @()
$sources += Get-ChildItem (Join-Path $Proj "java") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$sources += Get-ChildItem $Gen -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& "$JavaHome\bin\javac.exe" -encoding UTF-8 --release 11 -nowarn `
    -classpath $Jar -d $Cls $sources
if ($LASTEXITCODE -ne 0) { throw "javac 失败" }

Write-Host "4/6 转 dex (d8)"
$classFiles = Get-ChildItem $Cls -Recurse -Filter *.class | ForEach-Object { $_.FullName }
& "$Bt\d8.bat" --release --min-api 26 --lib $Jar --output $Dex $classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 失败" }

Write-Host "5/6 组装 APK"
Copy-Item (Join-Path $Out "base.apk") (Join-Path $Out "unsigned.apk") -Force
& "$JavaHome\bin\jar.exe" uf (Join-Path $Out "unsigned.apk") -C $Dex "classes.dex"
if ($LASTEXITCODE -ne 0) { throw "jar 打包失败" }
& "$Bt\zipalign.exe" -f 4 (Join-Path $Out "unsigned.apk") (Join-Path $Out "aligned.apk")
if ($LASTEXITCODE -ne 0) { throw "zipalign 失败" }

Write-Host "6/6 签名 (apksigner)"
$ks = Join-Path $env:USERPROFILE ".android\debug.keystore"
$apk = Join-Path $Root "VellumVoyage.apk"
& "$Bt\apksigner.bat" sign `
    --ks $ks --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey `
    --out $apk (Join-Path $Out "aligned.apk")
if ($LASTEXITCODE -ne 0) { throw "签名失败" }

Write-Host ""
Write-Host ("构建完成: " + $apk)
Write-Host ("大小: " + [math]::Round((Get-Item $apk).Length / 1KB, 1) + " KB")