# 构建与验证

- 当前配置为最低 API 33、`targetSdk 36`、`compileSdk 37.2`。以 `app/build.gradle` 为准。Android SDK 位于 `E:\Android\SDK`。本机 Android Studio Rabbit 3 Canary 3 已用项目默认的 AGP 9.4.0 完成同步。Gradle JDK 可使用带 `jlink` 的 Android Studio 内置 JBR 25。
- PowerShell 从项目根目录运行 `.\gradlew.bat :app:compileNonRootDebugSources --console=plain` 检查 Debug 的 Kotlin 和 Java 源码。需要安装包时运行 `.\gradlew.bat :app:assembleNonRootDebug --console=plain`，输出在 `app/build/outputs/apk/nonRoot/debug/`。遇到依赖下载问题时，按需使用本机代理 `127.0.0.1:7890`。
- Compose Preview 入口为 `app/src/debug/java/com/limelight/ui/miuix/InterfaceSettingsPreview.kt`。Android Studio 打开 **Split** 或 **Design**，按 `Ctrl+Shift+F5` 刷新。现有预览直接使用实际界面设置组件，覆盖 411 × 915 dp 的中文浅色和深色外观。保持预览代码及其工具依赖在 Debug 范围内。
- 串流菜单的布局可以打开 `app/src/debug/java/com/limelight/ui/miuix/StreamMenuPreview.kt` 查看。需要在设备上操作时，安装 Debug APK，从桌面打开「串流菜单测试」。它使用生产菜单组件和本地模拟状态，无需配对 Sunshine。
- 预览用于检查布局、色彩和对齐。涉及系统返回手势、系统栏、串流菜单或设备渲染时，优先在实体机上复测。修改系统栏时核对首次进入及主题切换后的图标对比度，修改玻璃或模糊时分别检查开关两种状态。使用 `adb devices -l` 确认目标，多设备时用 `adb -s <serial>`。交付时说明实际验证了哪些入口，以及仍待验证的结果。
