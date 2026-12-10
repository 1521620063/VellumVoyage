# 本项目的工具链开关：把 SDK / Gradle / 缓存全部指向项目内的 .local 目录
# 用法（在当前 PowerShell 会话里生效）：
#   . .\env.ps1
# 或者别的脚本里：
#   . (Join-Path $PSScriptRoot "env.ps1")

$root = $PSScriptRoot
if (-not $root) { $root = Split-Path -Parent $MyInvocation.MyCommand.Path }

$localRoot = Join-Path $root ".local"
$sdk       = Join-Path $localRoot "android-sdk"
$gradle    = Join-Path $localRoot "gradle"
$gradleHome = Join-Path $localRoot "gradle-home"
$kotlin    = Join-Path $localRoot "kotlin"

if (Test-Path $sdk) {
    $env:ANDROID_HOME = $sdk
    $env:ANDROID_SDK_ROOT = $sdk
    $env:PATH = (Join-Path $sdk "platform-tools") + ";" + $env:PATH
}

if (Test-Path $gradleHome) {
    # Gradle 的缓存和 wrapper 都落在项目里，不再写 %USERPROFILE%\.gradle
    $env:GRADLE_USER_HOME = $gradleHome
}

if (Test-Path $kotlin) {
    $env:KOTLIN_HOME = $kotlin
    $env:PATH = (Join-Path $kotlin "bin") + ";" + $env:PATH
}

# JDK：优先沿用已有的 JAVA_HOME，否则找几处常见安装位置
if (-not $env:JAVA_HOME -or -not (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
    $candidates = @(
        "C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot",
        "C:\Program Files\Java\jdk-21",
        "C:\Program Files\Java\jdk-17",
        "C:\Program Files\Android\Android Studio\jbr"
    )
    $found = $candidates | Where-Object { Test-Path (Join-Path $_ "bin\java.exe") } | Select-Object -First 1
    if (-not $found) {
        $found = (Get-ChildItem "C:\Program Files\Eclipse Adoptium" -Directory -ErrorAction SilentlyContinue |
                  Where-Object { Test-Path (Join-Path $_.FullName "bin\java.exe") } |
                  Select-Object -First 1).FullName
    }
    if ($found) { $env:JAVA_HOME = $found }
}
if ($env:JAVA_HOME) {
    $env:PATH = (Join-Path $env:JAVA_HOME "bin") + ";" + $env:PATH
}

# 依赖下载：本机如果开着 Clash 之类，自动套上本地代理
if (-not $env:HTTPS_PROXY) {
    foreach ($port in @(7897, 7890, 10809)) {
        $ok = Test-NetConnection -ComputerName 127.0.0.1 -Port $port -InformationLevel Quiet -WarningAction SilentlyContinue
        if ($ok) {
            $env:HTTP_PROXY = "http://127.0.0.1:$port"
            $env:HTTPS_PROXY = $env:HTTP_PROXY
            break
        }
    }
}

Write-Host ("ANDROID_HOME    = " + $env:ANDROID_HOME)
Write-Host ("GRADLE_USER_HOME= " + $env:GRADLE_USER_HOME)
Write-Host ("KOTLIN_HOME     = " + $env:KOTLIN_HOME)
Write-Host ("JAVA_HOME       = " + $env:JAVA_HOME)
Write-Host ("HTTP(S)_PROXY   = " + $env:HTTPS_PROXY)