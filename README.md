# Moonlight Aura

Moonlight Aura 是基于 [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) 独立维护的 Android 串流客户端，可将电脑上的游戏和桌面串流到手机或平板。界面使用 Jetpack Compose 构建，默认采用 Miuix，部分页面也支持 Material 3 Expressive。

> **由 AI 编写**　Moonlight Aura 在上游项目基础上新增和修改的代码由 OpenAI 的 GPT 模型编写。

**当前版本**　1.0（内部版本号 1）

**运行要求**　Android 12（API 31）或更新版本，`arm64-v8a` 或 `x86_64`。普通安装包无需 Root。

**界面语言**　简体中文、繁體中文、English、日本語，可跟随系统。部分繁体中文和日语文案会显示英文。

## 快速开始

1. 在电脑上安装并运行 [Sunshine](https://github.com/LizardByte/Sunshine)，让电脑和 Android 设备连接同一局域网。
2. 在 Android 设备上安装[从源码构建](#从源码构建)的 APK，打开 Moonlight Aura。若未发现电脑，点主机页右下角的「＋」，输入电脑的 IP 地址或主机名。
3. 点选主机，将客户端显示的配对码输入 Sunshine 的 Web 界面。配对成功后，点选桌面或游戏封面，选择启动。
4. 串流时使用系统返回手势或返回键打开侧栏。进入「显示」调整分辨率、帧率和码率，点「应用并重连」让改动在本次串流中生效。

## 界面与主题

点主机页右上角的设置按钮，进入「界面设置 → 界面风格」。切换风格后，已配对的主机、游戏库和串流设置保持不变。

| 界面风格 | 适用范围与取色 |
| --- | --- |
| Miuix | 默认风格。可选择主题色或开启系统动态取色，支持顶栏渐进模糊。 |
| Material 3 Expressive | 使用系统动态取色。已适配主机列表、添加与配对、游戏库与封面操作、设置与搜索、备份与恢复、能力检测和关于页面。 |

串流侧栏、二级页面和菜单编辑跟随界面风格，虚拟按键编辑器仍使用 Miuix。深色模式可选择浅色、深色或跟随系统。支持预测性返回的设备还可选择 Miuix 或 AOSP 返回动画。

## 串流与输入

- **自定义帧率**　在「设置 → 视频帧数 → 自定义帧率」添加、编辑或删除 1–1000 FPS 的整数值。保存后也可在串流侧栏的「显示」中选择。标有 ⚠︎ 的帧率超过屏幕最高刷新率，仍可选用。删除正在使用的自定义帧率后，默认帧率恢复为 60 FPS。
- **串流侧栏**　可调整选项顺序、隐藏选项，单独调节透明度和模糊强度。透明度为 0 时关闭模糊。
- **触控与输入**　支持触控板、鼠标直控、原生多点触控和双指缩放。触控板的 X、Y 轴灵敏度可分别调整。原生多点触控需要主机支持。
- **虚拟按键**　提供全键盘、虚拟手柄和分图层的虚拟按键编辑器。可以在串流中编辑当前按键布局，也可以单独导入、导出按键布局 JSON。
- **连接与后台**　支持移动数据独立码率和断线自动重连。切到后台时，可选择立即断开、返回时自动恢复、保持连接或保持连接并播放声音。
- **HDR 与自动码率**　在「设置 → 基本设置」选择 HDR 格式并校准亮度。自动码率、HDR10+、HLG、杜比视界 8.1／8.4 和亮度上报需要主机提供相应支持，详见 [Foundation Sunshine](https://github.com/AlkaidLab/foundation-sunshine)。
- **性能与检测**　性能栏可显示帧率、1% Low、音视频码率和延迟等指标。「能力检测」可查看屏幕、HDR、解码器和 Pyrowave 硬件条件。

## 备份与恢复

新版使用独立包名 `com.limelight.aura`，可与旧版并存。换机或从旧版迁移时，在原应用的「设置 → 备份与恢复」中分别导出应用设置和主机配对，再在新应用中恢复这两个文件。

| 备份文件 | 包含内容 | 恢复方式 |
| --- | --- | --- |
| `Moonlight-settings.json` | 串流参数、自定义帧率、界面偏好、串流菜单布局与外观、虚拟按键、手柄布局和隐藏应用列表 | 选择「导入设置」，确认后覆盖当前设置，保留主机配对。 |
| `Moonlight-hosts.mlpair` | 加密的主机列表和客户端配对身份 | 选择「恢复主机配对」，输入备份密码，核对主机列表后确认。 |

**恢复主机配对会整组替换当前主机列表和配对身份。** 原有主机可能需要重新配对。备份密码至少需要 8 个字符，遗失后无法恢复。

旧版单独导出的 `Moonlight-menu.json` 仍可通过「导入设置」打开。应用会识别该文件，只更新菜单排序、隐藏项、透明度和模糊度。

## 从源码构建

安装支持 Android SDK 37.2 的 Android Studio，并在 SDK Manager 安装 **Android SDK Platform 37.2** 和 **NDK 28.2.13676358**。可使用 Android Studio 自带的 JBR 25 作为 Gradle JDK。

```sh
git clone --branch aura --recurse-submodules https://github.com/wenjie2333/moonlight-android.git
cd moonlight-android
```

用 Android Studio 打开项目并完成 Gradle 同步，然后在项目根目录运行对应命令。

| 环境 | 构建命令 |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat :app:assembleNonRootDebug` |
| macOS / Linux | `./gradlew :app:assembleNonRootDebug` |

APK 输出到 `app/build/outputs/apk/nonRoot/debug/`。安装 Debug 版后，可从应用列表打开「串流菜单测试」，无需连接主机即可操作侧栏。

## 文档导航

[文档首页](docs/README.md) · [用户指南](docs/guide/README.md) · [构建与测试](docs/development/build-and-preview.md) · [串流与输入](docs/development/streaming.md) · [界面规范](docs/development/ui-guidelines.md) · [玻璃与渲染](docs/development/miuix-glass.md)

## 上游与许可证

项目代码采用 GNU GPL v3。Moonlight Android 提供串流和输入基础，Miuix 和 AndroidX Compose Material 3 提供界面组件。其他项目、资源及其具体用法见上游来源清单。[许可证](LICENSE.txt) · [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) · [Miuix](https://github.com/compose-miuix-ui/miuix) · [上游来源清单](docs/upstream-sources.md)
