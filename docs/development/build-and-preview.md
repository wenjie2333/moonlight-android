# 构建、预览与验证

当前版本为 `1.0`，内部版本号为 `316`。版本、包名和依赖以 [app/build.gradle](../../app/build.gradle) 为准。项目仅保留 `nonRoot` 变体，单个 APK 同时包含 `arm64-v8a` 和 `x86_64`。

## 构建环境

| 项目 | 当前配置 |
| --- | --- |
| Android | 最低 Android 12（API 31），目标 API 36，编译 SDK 37.2 |
| 原生代码 | NDK 28.2.13676358，使用 Git 子模块 |
| 构建工具 | [Gradle 9.7.1](../../gradle/wrapper/gradle-wrapper.properties)，[AGP 9.4.0](../../build.gradle)，Compose 编译器插件 2.5.0 |
| 界面 | Compose BOM 2026.12.00，Miuix 0.9.5-rc04 |

从仓库根目录执行以下 PowerShell 命令。首次检出时先初始化子模块。Gradle 的 JDK 可选 Android Studio 自带的 JBR 25，SDK 路径由本机的 `local.properties` 指定。macOS 和 Linux 使用 `./gradlew`。

```powershell
git submodule update --init --recursive
.\gradlew.bat :app:assembleNonRootDebug
.\gradlew.bat :app:assembleNonRootRelease
```

| 构建 | 包名 | `app/build/outputs/apk/` 下的产物 |
| --- | --- | --- |
| Debug | `com.limelight.miuix.debug` | `nonRoot/debug/app-nonRoot-debug.apk` |
| Release | `com.limelight.miuix.unofficial` | `nonRoot/release/app-nonRoot-release-unsigned.apk` |

Release 默认未签名，安装前需要签名。两个包名不同，配对记录和偏好各自保存。验证覆盖升级时使用同一包名和签名，检查「设置 → 关于」中的版本及已有主机列表。

## 预览与模拟串流

在 Android Studio 中打开 [界面设置预览](../../app/src/debug/java/com/limelight/ui/miuix/InterfaceSettingsPreview.kt) 或 [侧栏预览](../../app/src/debug/java/com/limelight/ui/miuix/StreamMenuPreview.kt)，选择 **Split** 或 **Design**。界面设置预览提供 411 × 915 dp 的中文浅色和深色样例。

安装 Debug 包后，从应用列表打开「串流菜单测试」。[模拟入口](../../app/src/debug/java/com/limelight/ui/miuix/StreamMenuTestActivity.kt) 使用本地状态，可离线检查布局、菜单切换和按键。验证主机输入、解码、网络恢复和后台行为时，使用真实串流。

## 回归测试

```powershell
.\gradlew.bat :app:testNonRootDebugUnitTest :app:lintNonRootDebug
.\gradlew.bat :app:assembleNonRootDebug :app:assembleNonRootDebugAndroidTest
```

[本地单元测试](../../app/src/test/java/com/limelight) 覆盖触控、快捷键、显示参数、重试策略、Surface 生命周期与布局 JSON。报告位于 `app/build/reports/tests/testNonRootDebugUnitTest/index.html` 和 `app/build/reports/lint-results-nonRootDebug.html`。

[设备端测试](../../app/src/androidTest/java/com/limelight/streaming/StreamDeviceTest.java) 使用 Android 系统错误码，并验证无关设备移除时的快捷键行为。可用 `:app:connectedNonRootDebugAndroidTest` 在已连接设备上运行。只测一台时，先用 `adb devices -l` 找到序列号，再将示例中的 `emulator-5554` 换成目标设备。

```powershell
$serial = 'emulator-5554'
adb -s $serial install -r app/build/outputs/apk/nonRoot/debug/app-nonRoot-debug.apk
adb -s $serial install -r app/build/outputs/apk/androidTest/nonRoot/debug/app-nonRoot-debug-androidTest.apk
adb -s $serial shell am instrument -w com.limelight.miuix.debug.test/androidx.test.runner.AndroidJUnitRunner
```

手动验证见 [串流与输入](streaming.md)、[界面规范](ui-guidelines.md) 和 [玻璃与渲染](miuix-glass.md)。记录测试设备、系统版本、操作路径和实际结果，区分模拟事件与真实硬件测试。
