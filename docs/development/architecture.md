# 架构与代码位置

Android 应用源码位于 [com.limelight](../../app/src/main/java/com/limelight)。下列路径以此目录为起点，资源位于 [res](../../app/src/main/res)，原生实现位于 [jni](../../app/src/main/jni)。

## 从功能定位代码

| 功能 | 入口和职责 |
| --- | --- |
| 主机发现与配对 | 从 `PcView.java` 查看用户操作，沿 `discovery/` 和 `computers/ComputerManagerService.java` 检查发现和状态更新，配对协议见 `nvstream/http/PairingManager.java` |
| 应用列表与封面 | `AppView.java` 管理应用操作，`grid/assets/CachedAppAssetLoader.java` 加载封面，Compose 负责显示 |
| 设置与备份 | [preferences.xml](../../app/src/main/res/xml/preferences.xml) 定义设置项，`preferences/PreferenceConfiguration.java` 读取串流配置。检查 `backup/SettingsBackup.kt` 与 `backup/PairingBackup.kt` 各自的导入范围 |
| 串流会话 | `Game.java` 协调生命周期，`streaming/` 里的控制器管理启动、输入、菜单和重连。具体调用顺序见[串流与输入](streaming.md) |
| 连接和音视频 | `nvstream/NvConnection.java` 管理连接，`nvstream/jni/MoonBridge.java` 对接原生层。解码和音频输出分别见 `binding/video/MediaCodecDecoderRenderer.java` 和 `binding/audio/AndroidAudioRenderer.java` |

## 界面入口

下表路径相对于 [ui/miuix](../../app/src/main/java/com/limelight/ui/miuix)。共享控件位于 `ui/components/`，页面状态位于 `ui/state/`。

| 文件 | 用途 |
| --- | --- |
| `MoonlightUi.kt` | 公用主题、Miuix 页面框架与顶栏 |
| `LibraryUi.kt`、`AddHostUi.kt` | 主机列表、主机应用列表和手动添加主机 |
| `SettingsUi.kt`、`../components/AppSearchList.kt` | 设置页面与列表搜索 |
| `InterfaceSettingsActivity.kt`、`InterfaceOptions.kt` | 界面设置子页、外观选项和偏好读写 |
| `PredictiveActivityBack.kt` | 预测性返回手势和动画 |
| `GameCover.kt` | 游戏封面与标题区域的过渡 |
| `../expressive/ExpressiveInterface.kt`、`../expressive/ExpressiveLibrary.kt` | Material 3 Expressive 界面风格和主机、应用列表 |
