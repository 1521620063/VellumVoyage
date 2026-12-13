# 云笺渡 APK 构建脚本（不依赖 Gradle daemon，直接用命令行工具链）
# 用法: pwsh -File build-apk.ps1
# 工具链全部指向项目内 .local 目录，不碰系统盘；Kotlin 用本地 kotlinc 编译

$ErrorActionPreference = "Stop"

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
. (Join-Path $Root "env.ps1")

$Sdk = $env:ANDROID_HOME
if (-not $Sdk -or -not (Test-Path $Sdk)) { throw "找不到 Android SDK，请检查 .local\android-sdk" }

$BtDir = Get-ChildItem (Join-Path $Sdk "build-tools") -Directory -ErrorAction SilentlyContinue |
         Sort-Object Name -Descending | Select-Object -First 1
if (-not $BtDir) { throw "找不到 build-tools" }
$Bt = $BtDir.FullName

$PlatDir = Get-ChildItem (Join-Path $Sdk "platforms") -Directory -ErrorAction SilentlyContinue |
           Sort-Object Name -Descending | Select-Object -First 1
if (-not $PlatDir) { throw "找不到 platforms，请先装一个 android-XX" }
$Jar = Join-Path $PlatDir.FullName "android.jar"

if (-not $env:JAVA_HOME) { throw "找不到 JDK，请设置 JAVA_HOME" }
$JavaHome = $env:JAVA_HOME

$KotlinHome = $env:KOTLIN_HOME
if (-not $KotlinHome -or -not (Test-Path $KotlinHome)) { throw "找不到 Kotlin 编译器，请检查 .local\kotlin" }
$Stdlib = Join-Path $KotlinHome "lib\kotlin-stdlib.jar"

$Proj = Join-Path $Root "app\src\main"
$Out  = Join-Path $Root "build-manual"
$Gen  = Join-Path $Out "gen"
$Cls  = Join-Path $Out "classes"
$Dex  = Join-Path $Out "dex"

if (Test-Path $Out) { Remove-Item $Out -Recurse -Force }
New-Item -ItemType Directory -Force -Path $Gen, $Cls, $Dex | Out-Null

Write-Host ("SDK         = " + $Sdk)
Write-Host ("build-tools = " + $BtDir.Name)
Write-Host ("Kotlin      = " + (Split-Path $KotlinHome -Leaf))

Write-Host "1/6 编译资源 (aapt2 compile)"
& (Join-Path $Bt "aapt2.exe") compile --dir (Join-Path $Proj "res") -o (Join-Path $Out "res.zip")
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile 失败" }

Write-Host "2/6 链接资源并生成 R.java (aapt2 link)"
& (Join-Path $Bt "aapt2.exe") link -o (Join-Path $Out "base.apk") `
    -I $Jar `
    --manifest (Join-Path $Proj "AndroidManifest.xml") `
    -R (Join-Path $Out "res.zip") `
    --java $Gen `
    --min-sdk-version 26 --target-sdk-version 35 `
    --version-code 3 --version-name "1.0.2" `
    --auto-add-overlay
if ($LASTEXITCODE -ne 0) { throw "aapt2 link 失败" }

Write-Host "3/6 先编译 R.java，再用 kotlinc 编译 Kotlin"
$rJava = Get-ChildItem $Gen -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& (Join-Path $JavaHome "bin\javac.exe") -encoding UTF-8 --release 11 -nowarn `
    -classpath $Jar -d $Cls $rJava
if ($LASTEXITCODE -ne 0) { throw "R.java 编译失败" }

$ktSources = Get-ChildItem (Join-Path $Proj "kotlin") -Recurse -Filter *.kt | ForEach-Object { $_.FullName }
$cp = "$Jar;$Cls;$Stdlib"
# 直接用 java 调编译器主类，绕开 kotlinc.bat（批处理会把分号 classpath 拆成多个参数）
$compilerJar = Join-Path $KotlinHome "lib\kotlin-compiler.jar"
& (Join-Path $JavaHome "bin\java.exe") -cp $compilerJar `
    org.jetbrains.kotlin.cli.jvm.K2JVMCompiler `
    -classpath $cp -jvm-target 11 -nowarn -d $Cls $ktSources
if ($LASTEXITCODE -ne 0) { throw "kotlinc 编译失败" }

Write-Host "4/6 转 dex (d8，含 kotlin-stdlib)"
$classFiles = Get-ChildItem $Cls -Recurse -Filter *.class | ForEach-Object { $_.FullName }
& (Join-Path $Bt "d8.bat") --release --min-api 26 --lib $Jar --output $Dex $classFiles $Stdlib
if ($LASTEXITCODE -ne 0) { throw "d8 失败" }

Write-Host "5/6 组装 APK"
Copy-Item (Join-Path $Out "base.apk") (Join-Path $Out "unsigned.apk") -Force
$jarTool = Join-Path $JavaHome "bin\jar.exe"
if (-not (Test-Path $jarTool)) { $jarTool = (Get-Command jar.exe -ErrorAction Stop).Source }
& $jarTool uf (Join-Path $Out "unsigned.apk") -C $Dex "classes.dex"
if ($LASTEXITCODE -ne 0) { throw "jar 打包失败" }
& (Join-Path $Bt "zipalign.exe") -f 4 (Join-Path $Out "unsigned.apk") (Join-Path $Out "aligned.apk")
if ($LASTEXITCODE -ne 0) { throw "zipalign 失败" }

Write-Host "6/6 签名 (apksigner)"
$ks = Join-Path $env:USERPROFILE ".android\debug.keystore"
if (-not (Test-Path $ks)) {
    # 没有现成的 debug keystore 就在项目内生成一个，不往用户目录写东西
    $ks = Join-Path $Root ".local\debug.keystore"
    New-Item -ItemType Directory -Force -Path (Split-Path $ks) | Out-Null
    if (-not (Test-Path $ks)) {
        & (Join-Path $JavaHome "bin\keytool.exe") -genkeypair -v `
            -keystore $ks -storepass android -keypass android -alias androiddebugkey `
            -keyalg RSA -keysize 2048 -validity 10000 `
            -dname "CN=Android Debug,O=Android,C=US" | Out-Null
    }
}
$apk = Join-Path $Root "VellumVoyage.apk"
& (Join-Path $Bt "apksigner.bat") sign `
    --ks $ks --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey `
    --out $apk (Join-Path $Out "aligned.apk")
if ($LASTEXITCODE -ne 0) { throw "签名失败" }
& (Join-Path $Bt "apksigner.bat") verify --verbose $apk
if ($LASTEXITCODE -ne 0) { throw "签名验证失败" }

Write-Host ""
Write-Host ("构建完成: " + $apk)
Write-Host ("大小: " + [math]::Round((Get-Item $apk).Length / 1KB, 1) + " KB")
