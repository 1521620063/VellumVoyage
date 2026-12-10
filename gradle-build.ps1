# 走 Gradle 构建（Android Studio 之外的命令行方式）
# 用法: pwsh -File gradle-build.ps1 assembleDebug
# 说明：Gradle 发行版和缓存都在 .local 里，不会写到 %USERPROFILE%\.gradle

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
. (Join-Path $Root "env.ps1")

$gradleBat = Join-Path $Root ".local\gradle\bin\gradle.bat"
if (-not (Test-Path $gradleBat)) {
    Write-Host "缺少 .local\gradle，请先下载 Gradle 发行版解压到 .local\gradle"
    exit 1
}

Set-Location $Root
if ($args.Count -eq 0) {
    & $gradleBat assembleDebug
} else {
    & $gradleBat @args
}