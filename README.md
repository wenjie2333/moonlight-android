# Moonlight Miuix

Moonlight Miuix 是基于 [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) 独立维护的 Android 串流客户端，可将电脑上的游戏和桌面串流到手机或平板。主机列表、游戏库、设置和串流菜单使用 Jetpack Compose 与 Miuix 组件。

> **由 AI 编写**　Moonlight Miuix 在上游项目基础上新增和修改的代码由 OpenAI 的 GPT 模型编写。

**当前版本**　1.0（316）

**运行要求**　Android 12（API 31）或更新版本，`arm64-v8a` 或 `x86_64`。普通安装包无需 Root。

## 主要功能

- **界面与主题**　支持浅色、深色、系统动态取色、顶栏渐进模糊，以及 Miuix 和 AOSP 样式的预测性返回。
- **串流侧栏**　串流时用系统返回手势或返回键打开。可调整选项顺序、隐藏选项，也可调节侧栏透明度和模糊强度。
- **触控与输入**　支持触控板、鼠标直控、原生多点触控和双指缩放。提供全键盘和分图层的虚拟按键编辑器，可在串流中编辑当前布局，也可导入、导出 JSON 布局。原生多点触控需要主机支持。
- **显示与连接**　串流侧栏的「显示」可修改分辨率、帧率和码率，应用时会重连当前串流。支持移动数据独立码率和断线自动重连。切到后台时，可选择立即断开、返回时自动恢复、保持连接或保持连接并播放声音。自动码率需要主机支持对应接口。[Foundation Sunshine](https://github.com/AlkaidLab/foundation-sunshine)
- **HDR**　从主设置的「基本设置」选择 HDR 格式并校准亮度。HDR10+、HLG、杜比视界 8.1／8.4 和亮度上报需要兼容的 Foundation Sunshine 主机。
- **性能与检测**　可选择性能栏显示的项目，包括帧率、1% Low、音视频码率和延迟。能力检测可查看屏幕、HDR、解码器和 Pyrowave 硬件条件。

## 安装与配对

1. 在 Android 设备上安装按照下文构建的 APK。
2. 在电脑上安装并运行串流主机，首次配对时让电脑和 Android 设备连到同一局域网。[Sunshine](https://github.com/LizardByte/Sunshine)
3. 在 Moonlight Miuix 中点选主机。搜索不到时，可用主机列表右下角的加号手动输入电脑 IP。
4. 在 Sunshine 的 Web 界面输入客户端显示的配对码。配对后从客户端打开桌面或游戏。

## 从源码构建

安装支持 Android SDK 37.2 的 Android Studio，并在 SDK Manager 安装 **Android SDK Platform 37.2** 和 **NDK 28.2.13676358**。可使用 Android Studio 自带的 JBR 25 作为 Gradle JDK。

```sh
git clone --branch miuix --recurse-submodules https://github.com/wenjie2333/moonlight-android.git
cd moonlight-android
```

用 Android Studio 打开项目并完成 Gradle 同步，然后在项目根目录运行对应命令。

| 环境 | 构建命令 |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat :app:assembleNonRootDebug` |
| macOS / Linux | `./gradlew :app:assembleNonRootDebug` |

APK 输出到 `app/build/outputs/apk/nonRoot/debug/`。安装 Debug 版后，可从应用列表打开「串流菜单测试」，无需连接主机即可操作侧栏。

## 开发文档

[构建与测试](docs/build-and-preview.md) · [串流与输入](docs/streaming.md) · [界面规范](docs/ui-guidelines.md) · [玻璃与渲染](docs/miuix-glass.md)

## 上游与许可证

项目代码采用 GNU GPL v3。Moonlight Android 提供串流和输入基础，Miuix 提供 Compose 界面组件。其他项目、资源及其具体用法见上游来源清单。[许可证](LICENSE.txt) · [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) · [Miuix](https://github.com/compose-miuix-ui/miuix) · [上游来源清单](docs/upstream-sources.md)
