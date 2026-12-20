# Moonlight Aura 上游来源

## 已使用的代码和依赖

| 项目 | 在本项目中的用途 |
| --- | --- |
| [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) | 项目基线，提供主机发现、配对、应用列表、串流、手柄输入和设置逻辑。 |
| [Moonlight Common C](https://github.com/moonlight-stream/moonlight-common-c) | `app/src/main/jni/moonlight-core/moonlight-common-c` 子模块，提供串流协议和输入。其子模块包括 [ENet](https://github.com/cgutman/enet) 和 [nanors](https://github.com/sleepybishop/nanors)。 |
| [Moonlight Mobile Dependencies](https://github.com/cgutman/moonlight-mobile-deps) | `app/src/main/jni/moonlight-core/Build.txt` 记录了 Opus 和 OpenSSL 静态库的构建来源。 |
| [Moonlight V+ 的 AC-3 封装器](https://github.com/qiin2333/moonlight-vplus/blob/91bbd3678c16c1e5a9ef5b1e5ce82e8e896e4545/app/src/main/java/com/limelight/binding/audio/Ac3Iec61937Packetizer.kt) | 直接复用 GPL-3.0-only 的 `binding/audio/Ac3Iec61937Packetizer.kt`，在 AC-3 兼容模式下将 48 kHz 的压缩帧打包为 IEC 61937 数据突发。 |
| [AndroidX](https://github.com/androidx/androidx) | Jetpack Compose、Activity Compose 和 Debug 预览工具。[Compose Material 3](https://github.com/androidx/androidx/tree/androidx-main/compose/material3/material3) 1.5.0（Apache-2.0）用于界面设置中的 Expressive 主题、顶栏和控件。 |
| [Miuix](https://github.com/compose-miuix-ui/miuix/tree/v0.9.5-rc06) | 使用 `0.9.5-rc06` 的 UI、偏好、模糊、玻璃和 `miuix-icons-symbol`，覆盖主题、顶栏、搜索、弹窗和串流菜单。[Apache-2.0](https://github.com/compose-miuix-ui/miuix/blob/v0.9.5-rc06/LICENSE) |
| [Bouncy Castle](https://github.com/bcgit/bc-java) | 配对所需的加密和证书处理。 |
| [JCodec](https://github.com/jcodec/jcodec) | H.264 视频参数集的解析和修改。 |
| [OkHttp](https://github.com/square/okhttp) | 主机 HTTP 和 HTTPS 请求。 |
| [JmDNS](https://github.com/jmdns/jmdns) | 局域网主机发现。 |
| [ShieldControllerExtensions](https://github.com/cgutman/ShieldControllerExtensions) | SHIELD 手柄扩展支持。 |
| [desugar_jdk_libs](https://github.com/google/desugar_jdk_libs) | Android 构建时的 Java 标准库兼容支持。 |

Gradle 依赖和版本见 [app/build.gradle](../app/build.gradle)。原生子模块地址见根目录及 Moonlight Common C 的 `.gitmodules`。

## 测试依赖

| 项目 | 声明版本 | 用途 |
| --- | --- | --- |
| [JUnit 4](https://github.com/junit-team/junit4) | 4.13.2 | 本地回归测试和断言 |
| [Mockito](https://github.com/mockito/mockito) | 5.18.0 | 在 JVM 中模拟 Android 事件、串流连接、音视频渲染器和回调 |
| [JSON-java](https://github.com/stleary/JSON-java) | 20240303 | 在 JVM 中解析和验证虚拟按键布局 JSON |
| [AndroidX Test](https://github.com/android/android-test) | runner 1.7.0 | 在模拟器和实体机上运行 AndroidJUnitRunner 测试 |

以上依赖分别声明在 `testImplementation` 和 `androidTestImplementation` 中。运行方式见 [构建与验证](development/build-and-preview.md)。

## 已使用的外部资源

- 串流菜单的 `stream_status_*.xml` 使用 Android Open Source Project 的 Android 17 资源（`android-17.0.0_r1`，[Apache-2.0](licenses/miuix-apache-2.0.txt)）。四格移动信号和 Wi-Fi 来自 [SettingsLib](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/packages/SettingsLib/res/drawable/)，飞行模式来自 [SystemUI](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/packages/SystemUI/res/drawable/)。移动网络代际标识使用 [Android 17 QPR2 SettingsLib](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-qpr2-release/packages/SettingsLib/res/drawable/) 的 `ic_*_mobiledata_updated.xml`（Apache-2.0）。图标已重命名。默认网络显示策略参考 [WifiViewModel](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-qpr2-release/packages/SystemUI/src/com/android/systemui/statusbar/pipeline/wifi/ui/viewmodel/WifiViewModel.kt) 和 [MobileIconViewModel](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-qpr2-release/packages/SystemUI/src/com/android/systemui/statusbar/pipeline/mobile/ui/viewmodel/MobileIconViewModel.kt)。
- 串流菜单电池移植自 Android Open Source Project 的 Android 17 QPR2 SystemUI（`android17-qpr2-release`，[Apache-2.0](licenses/miuix-apache-2.0.txt)）。[UnifiedBattery.kt](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-qpr2-release/packages/SystemUI/src/com/android/systemui/statusbar/pipeline/battery/ui/composable/UnifiedBattery.kt) 负责测量、布局与绘制，[BatteryFrame.kt、BatteryGlyph.kt、BatteryColors.kt](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-qpr2-release/packages/SystemUI/src/com/android/systemui/statusbar/pipeline/battery/shared/ui/) 提供轮廓、数字、闪电、省电符号和颜色。保留原授权头，改用项目包名，由 `StreamMenuStatusBar.kt` 提供电池状态和百分比偏好，移除 SystemUI 专用 ViewModel 依赖。
- 串流菜单通过 `StreamMenuStatusBar.kt` 尝试读取设备上的 `/system/fonts/MiSansVF.ttf`，读取不到时使用系统默认字体。

## 实现参考

- 音频直通的自动选型、缓冲区、7.1.4 声道配置和系统空间音频参考 V+ 的 [PreferenceConfiguration](https://github.com/qiin2333/moonlight-vplus/blob/91bbd3678c16c1e5a9ef5b1e5ce82e8e896e4545/app/src/main/java/com/limelight/preferences/PreferenceConfiguration.kt#L1602) 和 [SmartAudioRenderer、AndroidAudioRenderer 及各直通输出](https://github.com/qiin2333/moonlight-vplus/tree/91bbd3678c16c1e5a9ef5b1e5ce82e8e896e4545/app/src/main/java/com/limelight/binding/audio)。Aura 在启动和恢复串流前按主机和输出设备选择格式。
- 音频协商参考 V+ Common C（GPL-3.0）的 [SDP 属性](https://github.com/qiin2333/moonlight-common-c/blob/0bebe7a182f68e9d1722136d5144c14afc46702e/src/SdpGenerator.c#L628) 与 [多声道解析](https://github.com/qiin2333/moonlight-common-c/blob/0bebe7a182f68e9d1722136d5144c14afc46702e/src/RtspConnection.c#L788)，并核对了 Foundation Sunshine 的[直通格式及声道限制](https://github.com/AlkaidLab/foundation-sunshine/blob/f71e44a8844fb3d5bb9000ab4dabc3320a5a5c06/src/rtsp.cpp#L1903)和 [12 声道映射](https://github.com/AlkaidLab/foundation-sunshine/blob/f71e44a8844fb3d5bb9000ab4dabc3320a5a5c06/src/rtsp.cpp#L2241)。Aura 在 `audio_protocol.c`、`audio_attributes.h` 和 `gradle/aura-core.gradle` 中接入这些扩展。

- 触控和鼠标模式参考月光·阿西西。多手势触控板的手势识别器改编自该项目，串流输入和画面缩放接入本项目的视图及连接对象，遵循 GPL-3.0。[月光·阿西西手势识别器](https://github.com/Axixi2233/moonlight-android/blob/feb975a38d1ad617a7ebb19b286b06e8259f85a9/app/src/main/java/com/limelight/extensions/input/touch/MultiGestureTouchContext.java)
- 串流画面的缩放模式参考 Moonlight V+ 和月光·阿西西，使用 Android 手势检测器处理双指缩放、单指平移和双击复位，画面变换由本项目的 `StreamView` 应用。[V+ PanZoomHandler](https://github.com/qiin2333/moonlight-vplus/blob/0ea802d9713d1510630b813298c08ca4864a0f6f/app/src/main/java/com/limelight/utils/PanZoomHandler.kt) · [月光·阿西西缩放手势](https://github.com/Axixi2233/moonlight-android/blob/feb975a38d1ad617a7ebb19b286b06e8259f85a9/app/src/main/java/com/limelight/ui/video/VideoZoomGestureOverlay.java)
- 自动码率通过配对后的 HTTPS 接入 Foundation Sunshine 的 ABR 接口。主机处理网络反馈并应用新码率。[Foundation Sunshine 2026.1202 ABR API](https://github.com/AlkaidLab/foundation-sunshine/blob/d1bf61510a20169f012deb1d8035ab9fe952696e/src/nvhttp/abr_api.cpp)
- HDR10+、HLG 和亮度校准使用 Foundation Sunshine 的 RTSP 和 HTTPS 扩展。`hdr_sdp.c` 追加动态 HDR 能力，HLG 使用 `dynamicRangeMode=2`。`NvHTTP.java` 发送峰值亮度、全屏亮度和黑位。[RTSP 协商](https://github.com/AlkaidLab/foundation-sunshine/blob/d1bf61510a20169f012deb1d8035ab9fe952696e/src/rtsp.cpp) · [亮度参数](https://github.com/AlkaidLab/foundation-sunshine/blob/d1bf61510a20169f012deb1d8035ab9fe952696e/src/nvhttp.cpp)
- HEVC HDR10+ 的动态元数据保留方式参考 Moonlight V+ 的 GPL-3.0 分包器。`app/src/main/jni/moonlight-core/VideoDepacketizer.c` 基于官方 Common C 的同名文件，在协商成功后保留 HEVC 前缀 SEI，并随画面交给 MediaCodec。[Moonlight Common C 分包器](https://github.com/moonlight-stream/moonlight-common-c/blob/874ac9548f1bd6f095ef2b435c42cdde460e7821/src/VideoDepacketizer.c) · [V+ Common C 分包器](https://github.com/qiin2333/moonlight-common-c/blob/7f996093d20fad2d50029170da16506828b33152/src/VideoDepacketizer.c)
- 杜比视界 Profile 8.1 和 8.4 采用 Foundation Sunshine 的 HEVC 动态 HDR 协商。MediaCodec 的 Profile 8 探测、配置记录、启动色彩参数和高通输出选项参考 Moonlight V+ 的 GPL-3.0 实现。[Foundation Sunshine 协商](https://github.com/AlkaidLab/foundation-sunshine/blob/d1bf61510a20169f012deb1d8035ab9fe952696e/src/hdr/dynamic_hdr_selection.h) · [V+ 解码器](https://github.com/qiin2333/moonlight-vplus/blob/0ea802d9713d1510630b813298c08ca4864a0f6f/app/src/main/java/com/limelight/binding/video/MediaCodecDecoderRenderer.kt)
- 小键盘 Enter 和 PrtSc 的协议扩展位参考 Moonlight Qt 的 `app/streaming/input/keyboard.cpp`。客户端分别记录两个 Enter 的按下状态，并在松开时发回相应的扩展位。[Moonlight Qt 扩展键支持](https://github.com/moonlight-stream/moonlight-qt/commit/c0f62ad64e974b392903aa8d0c262fa9075c0205)
- Android 12 的模糊兼容处理参考 [Miuix Demo 清单](https://github.com/compose-miuix-ui/miuix/blob/v0.9.5-rc04/example/android/src/main/AndroidManifest.xml)，仅对模糊库覆盖最低版本声明，运行时按着色器支持情况启用。
- 设置页组件、外观选项和预测性返回动效参考 Miuix 的示例应用。[Miuix Demo](https://github.com/compose-miuix-ui/miuix/tree/main/example)
- 关于页的应用信息和链接卡片布局参考 Miuix Demo，两组选项使用示例中的 `GlassCard`。[Miuix Demo 关于页](https://github.com/compose-miuix-ui/miuix/blob/d15a2e270566cab3c5348e2439f9404f3a00681a/example/shared/src/commonMain/kotlin/AboutPage.kt)
- 关于页的 OS3 着色器、色点预设和动画时序改编自 Miuix Demo 1.1.0（1534）。标题和 Moonlight 标志沿用 Demo 的背景采样和混色方式。[背景源码](https://github.com/compose-miuix-ui/miuix/tree/d15a2e270566cab3c5348e2439f9404f3a00681a/example/shared/src/commonMain/kotlin/component/effect) · [标题取色](https://github.com/compose-miuix-ui/miuix/blob/d15a2e270566cab3c5348e2439f9404f3a00681a/example/shared/src/commonMain/kotlin/AboutPage.kt) · [Apache-2.0](licenses/miuix-apache-2.0.txt)
- 编辑串流菜单的取消和保存按钮使用 Miuix Demo 弹窗的 `Symbol.Close1` 和 `Symbol.Ok`。[Miuix 0.9.5-rc04 弹窗示例](https://github.com/compose-miuix-ui/miuix/blob/v0.9.5-rc04/example/shared/src/commonMain/kotlin/component/BottomSheetSection.kt)
- 控件层管理参考 [Zalith Launcher 2 的 ControlEditorElements.kt](https://github.com/ZalithLauncher/ZalithLauncher2/blob/96d726a05d38dfb4d9e3e2811a6d203510c48482/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/ui/screens/main/control_editor/ControlEditorElements.kt)（GPL-3.0），在 LayerManager.kt 中实现临时显隐、聚焦、属性入口、排序手柄和新建。
- 虚拟按键参考 Zalith 的编辑交互及 JSON 格式。Moonlight 用 `KeyboardLayoutJson.kt` 解析其布局，用自己的编辑器和按键视图处理显示及输入。[Zalith Launcher 2 LayerController](https://github.com/ZalithLauncher/ZalithLauncher2/tree/main/LayerController)
- `GameCover.kt` 参考 Melox 推荐卡片的效果，用透明度渐变把原封面和底部模糊衔接起来。`LibraryUi.kt` 参考其整图加权取色思路，用缩小后的整张封面计算颜色。[Melox](https://github.com/Inefy-03/Melox) · [推荐卡片参考](https://github.com/Inefy-03/Melox/blob/fd1f0b760f908ab68f2a28371fc04856d66f62ae/app/src/main/java/com/melox/player/ui/screen/home/HomeScreen.kt#L786-L858) · [取色参考](https://github.com/Inefy-03/Melox/blob/fd1f0b760f908ab68f2a28371fc04856d66f62ae/app/src/main/java/com/melox/player/ui/component/library/ArtworkColor.kt)
- `docs/ui-guidelines.md` 和 `docs/miuix-glass.md` 参考 Mishka 的界面规范和 Miuix Glass 迁移指南。[Mishka 文档](https://github.com/YuKongA/Mishka/tree/main/docs)
- `StreamMenu.kt` 的侧栏开合沿用 Android 页面切换的位移和淡入淡出节奏，通过公开系统插值器在 Compose 中驱动侧栏。[AOSP 进入动画](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/res/res/anim/activity_open_enter.xml) · [AOSP 退出动画](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/res/res/anim/activity_close_exit.xml)
- 串流菜单的 12 小时制时段参考小米主题的 `aa` 格式和澎湃 OS 4.0.2 的时段划分，使用应用自己的格式化逻辑。[小米时间日期格式](https://zhuti.designer.xiaomi.com/docs/grammar/#%E6%97%B6%E9%97%B4%E6%97%A5%E6%9C%9F)

- 性能浮层的 1% Low 参考 Moonlight V+ 的 GPL-3.0 帧间隔统计，使用最近帧间隔 P99 的倒数。音视频码率、流量和串流时长参考月光·阿西西的详情面板，音频流量在 JNI 分发到 Opus 解码或直通输出前累计。[V+ FrameIntervalTracker](https://github.com/qiin2333/moonlight-vplus/blob/0ea802d9713d1510630b813298c08ca4864a0f6f/app/src/main/java/com/limelight/binding/video/FrameIntervalTracker.kt) · [月光·阿西西性能详情](https://github.com/Axixi2233/moonlight-android/blob/feb975a38d1ad617a7ebb19b286b06e8259f85a9/app/src/main/java/com/limelight/Game.java#L4860)

- 能力检测参考 Moonlight V+ 的报告内容。Pyrowave 的 Vulkan 探测和硬件前置条件改编自 GPL-3.0-only 的 pyrowave_capabilities.cpp 和 PyrowaveCapabilities.kt，通过本项目的 Miuix 页面与屏幕和 MediaCodec 信息一起展示。[Vulkan 探测](https://github.com/qiin2333/moonlight-vplus/blob/0ea802d9713d1510630b813298c08ca4864a0f6f/app/src/main/jni/moonlight-core/pyrowave_capabilities.cpp) · [硬件前置条件](https://github.com/qiin2333/moonlight-vplus/blob/0ea802d9713d1510630b813298c08ca4864a0f6f/app/src/main/java/com/limelight/preferences/PyrowaveCapabilities.kt)

- 能力检测的解码器 Profile、P010、4K 和 HEVC 色彩请求探测参考 Moonlight V+ 的 GPL-3.0 能力报告。HDR 显示指标来自 Android Display API。[V+ 能力检测](https://github.com/qiin2333/moonlight-vplus/blob/0ea802d9713d1510630b813298c08ca4864a0f6f/app/src/main/java/com/limelight/preferences/CapabilityDiagnosticActivity.kt#L595)

- 后台串流的四种模式参考 Moonlight V+ 的 GPL-3.0 设置。本项目沿用自己的前台恢复流程，并在保持连接时暂停视频呈现、按模式控制音频。[V+ 后台模式](https://github.com/qiin2333/moonlight-vplus/blob/0ea802d9713d1510630b813298c08ca4864a0f6f/app/src/main/java/com/limelight/preferences/SettingsModePolicy.kt)
- 临时串流参数的处理对照了[月光·阿西西的后台重连](https://github.com/Axixi2233/moonlight-android/blob/f0c5967c5e06161c1ad870a4015b8f4607f89c23/app/src/main/java/com/limelight/Game.java#L6039)和 [V+ 的显示参数保存](https://github.com/qiin2333/moonlight-vplus/blob/2f27d9f4b0dd735350eceb1466b42e0a43b14ea7/app/src/main/java/com/limelight/gamemenu/BitrateCardController.kt#L399)与[重建流程](https://github.com/qiin2333/moonlight-vplus/blob/2f27d9f4b0dd735350eceb1466b42e0a43b14ea7/app/src/main/java/com/limelight/Game.kt#L527)。仅参考行为，Aura 自行实现会话内的参数保存与恢复。

引入或替换外部代码、资源时，在这里记录项目链接和用途。复制或改编的资源同时记录原文件路径、版本或提交及授权信息。
- Expressive 主机页的[设置图标](https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsrounded/settings/default/24px.svg)、能力检测页的[复制图标](https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsrounded/content_copy/default/24px.svg)和串流菜单图标（`res/drawable/ms_*.xml`）来自 [Google Material Symbols Rounded](https://fonts.google.com/icons)（[Apache-2.0](https://github.com/google/material-design-icons/blob/master/LICENSE)）。将 24 px SVG 转为 Android 矢量资源，原始地址保留在各文件头。
- Expressive 分组列表参考 [HomeTint 的 Lists.kt](https://github.com/ShiomiMio/HomeTint/blob/cb95001fb1dee818c3d024325db2c5a290c8a898/app/src/main/java/moe/shiomi/hometint/app/ui/Lists.kt)（GPL-3.0-or-later）的组件选型和分组方式，使用 AndroidX Material 3 原生 `SegmentedListItem`、`segmentedShapes` 与 `SegmentedGap`。
- Expressive 深浅色切换参考 [Compose Material 3 Expressive Catalog 的 ButtonGroupWithCustomItemSample](https://github.com/emertozd/Compose-Material-3-Expressive-Catalog/blob/226107c7256e3983890b50c67b861f3edf7777b9/app/src/main/java/com/emertozd/compose/catalog/samples/ButtonGroupSamples.kt)（Android Open Source Project，Apache-2.0），在 `ExpressiveInterface.kt` 中适配为纯文字单选，使用 `ButtonGroup`、`animateWidth` 和短按反馈。
- 深浅色预览图参考 [Miuix Demo 的 ThemeModeIllustration](https://github.com/compose-miuix-ui/miuix/blob/e636bd6c07f14d588fe084f0c3a5b57eafe20230/example/shared/src/commonMain/kotlin/ThemeSettingsPage.kt)（Apache-2.0），在 InterfaceSettingsActivity.kt 中按卡片尺寸绘制示意图，宽屏居中缩放。
