# 云笺渡 · VellumVoyage

给「按上次做完起算周期」的琐事做的安卓小工具。为浇花、喂鱼这类**间隔不同、还会拖延**的事情准备。

同类提醒软件几乎都按固定日期重复：设成每 3 天，就永远是 3、6、9 号。可现实是——今天浇完，三天后未必浇得成，第四天才浇，那下次就该从第四天起算。云笺渡只做这件事，并且把它做到桌面上。

## 它怎么算时间

**上次打卡那天 + N 天 = 下次该做的日子。**

- 8 月 1 日浇了 3 天组 → 8 月 4 日提醒
- 4 日没浇，5 日才浇 → 从 5 日起算，8 月 8 日再提醒

晚做几天，整个节奏自动往后挪，不用手动改日期。

## 功能

- **桌面小部件**：列出所有事项并标注「逾期 2 天 / 今天 / 5 天后」，**点条目本身就是打卡**，勾完立即生成下一条
- **按完成日重复**：不是固定日程，逾期不惩罚、不堆积，只顺延
- **通知提醒**：到点推送，通知栏带「已完成」按钮，不开 App 也能打卡
- **自定义**：名称、间隔天数（1–365）、每日提醒时刻都可改，可增删
- **落地即用**：首次启动内置六项（浇水 3/7/14/20 天组、喂鱼 5 天、换水 7 天），改成自己需要的即可

## 安装

1. 把 `VellumVoyage.apk` 传到手机，点开安装。MIUI / 澎湃 OS 需先允许「安装未知来源应用」。
2. **先打开一次 App**，让它写好初始清单并申请通知权限（小部件读的是这份数据，没开过会是空的）。
3. 桌面长按空白处 → 小部件 → 「云笺渡 · 待办」→ 拖到桌面。

小米上必做三件事，否则提醒会被系统吞掉：设置 → 应用管理 → 云笺渡 → **省电策略改「无限制」**、**允许自启动**、**允许通知并把提醒频道设为重要/横幅**。

## 项目结构

```
app/src/main/kotlin/com/han/velumvoyage/
├── Item.kt            数据模型与日期计算（daysLeft / nextDue / nextDueMillis）
├── ItemStore.kt       SharedPreferences 持久化；seed() 是首次启动的默认六项
├── Alarms.kt          AlarmManager 精确闹钟排期
├── AlarmReceiver.kt    到点通知（带「已完成」动作）
├── BootReceiver.kt    重启 / 覆盖安装 / 改时间后重建闹钟
├── MainActivity.kt    清单界面，长按行可编辑或删除
├── WidgetProvider.kt   小部件入口，处理条目点击 ACTION_DONE
├── WidgetService.kt    RemoteViewsService，小部件列表工厂
└── Widgets.kt          刷新小部件的公共封装
```

想改默认项、文案、配色，改这几处就够。界面是纯 `RemoteViews` + 原生 View，无第三方依赖；语言为 Kotlin。

## 构建

环境：JDK 17+、Android SDK（compileSdk 35、build-tools 35.0.0）。

**依赖尽量落在项目目录内**，全部收在 `.local/`（已 gitignore）：

```
.local/
├── android-sdk/     Android SDK（platform-tools / platforms / build-tools）
├── gradle/          Gradle 发行版
├── gradle-home/     GRADLE_USER_HOME，依赖缓存都在这
├── kotlin/          Kotlin 编译器与 kotlin-stdlib.jar
└── debug.keystore   签名用，没有现成的会自动生成
```

`env.ps1` 负责把 `ANDROID_HOME`、`GRADLE_USER_HOME`、`KOTLIN_HOME`、`JAVA_HOME` 指向上面这些路径，并顺带套上本机代理。单独用某个脚本时会自动加载它；想在当前终端手动生效：

```powershell
. .\env.ps1
```

两种构建方式：

```powershell
# 方式一：不走 Gradle daemon，直接用 SDK + kotlinc 命令行工具，最快
pwsh -File build-apk.ps1

# 方式二：走 Gradle（等价于 assembleDebug）
pwsh -File gradle-build.ps1 assembleDebug
```

方式一的编译链：`aapt2` 生成 `R.java` → `javac` 编 R.java → `kotlinc` 编全部 `.kt`（classpath 含 android.jar、已编类和 kotlin-stdlib）→ `d8` 合入 stdlib 转 dex → `zipalign` → `apksigner`。

产物 `VellumVoyage.apk`，debug 签名，自用足够；上架应用商店需换正式签名。

Android Studio 打开工程时，`local.properties` 里的 `sdk.dir` 已指向 `.local/android-sdk`。

## 技术取舍

- 目标 API 35 / 最低 API 26，单 Activity + 一个集合型小部件；Kotlin stdlib 打入 dex，APK 约 620 KB
- 提醒走 `AlarmManager.setExactAndAllowWhileIdle`，被系统降级为非精确闹钟时可能晚几分钟
- 小部件每 30 分钟自动刷新一次剩余天数，跨零点最多滞后半小时
- 数据只存本机，无网络权限、无账号、无云同步