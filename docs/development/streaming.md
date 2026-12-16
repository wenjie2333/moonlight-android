# 串流与输入

从 [Game.java](../../app/src/main/java/com/limelight/Game.java) 查看 Activity 生命周期和各模块的调用顺序。下表中的控制器位于 [streaming 目录](../../app/src/main/java/com/limelight/streaming)。

| 场景 | 主要代码 | 排查重点 |
| --- | --- | --- |
| 启动与显示 | `StreamLaunchController`、`StreamConfigFactory` | 解码器能力、HDR 回退、帧率限制、移动网络与临时码率 |
| 画面与后台 | `StreamSession`、`BackgroundStreamController` | Surface 销毁和重建顺序、音频静音、输入恢复 |
| 断线与重试 | `StreamNetworkMonitor`、`StreamReconnectController`、`StreamConnectionErrorHandler` | 网络变化、重试次数、终止原因和错误提示 |
| 输入捕获 | `StreamInputCaptureController`、`StreamKeyboardHandler`、`StreamMouseHandler` | 窗口焦点、修饰键、系统光标、设备拔出 |
| 触控与虚拟输入 | `StreamTouchDispatcher`、`VirtualInputController` | 多点取消、触控板、全键盘、按键编辑器 |
| 菜单和统计 | `StreamMenuController`、`StreamPerformanceController`、`StreamStatisticsReporter`、`StreamNotificationController` | 菜单关闭回调、性能信息、结束统计和网络提示 |

## 输入按下与释放

[StreamMouseButtons](../../app/src/main/java/com/limelight/streaming/StreamMouseButtons.java) 按鼠标按钮记录所有仍在按住它的来源。实体设备使用 Android 设备 ID，触控板、直接触控、多手势和手柄模拟鼠标分别持有自己的来源。第一次按下和最后一次松开才向主机发包。新增鼠标输入路径时复用当前串流的同一个实例。

窗口失焦时释放已转发的输入，取消拖动定时器和原生触点。恢复焦点时，延迟捕获仍要检查连接、前台状态和菜单。三指轻点在最后一指抬起时消费手势，紧接着的普通点击应正常转发。快捷键等待修饰键松开期间，拔出无关设备应保留待执行动作。

## 后台与画面恢复

| 「Moonlight 进入后台时」选项 | 预期行为 |
| --- | --- |
| 立即断开连接 | 终止当前连接，取消待执行的重连 |
| 断开，返回时自动恢复 | 默认选项。断开后保存恢复意图，返回时尝试恢复原会话 |
| 保持串流连接 | 隐藏视频输出并静音，返回时恢复画面、音频和输入 |
| 保持连接并播放声音 | 隐藏视频输出，继续播放音频 |

保持连接时，菜单、全键盘和按键编辑器会临时释放捕获。进入后台应保存打开菜单前的捕获状态。返回前台与 Surface 重建可能按任意顺序发生，画面就绪后再恢复呈现。切换渲染目标失败时走会话恢复流程。

## 重连策略

[重连控制器](../../app/src/main/java/com/limelight/streaming/StreamReconnectController.java) 判断连接阶段和错误码，[NvConnection](../../app/src/main/java/com/limelight/nvstream/NvConnection.java) 判断主机上的应用能否恢复。自动重连开启时，连续失败最多重试 3 次，分别延迟 1、2、3 秒。到期时仍无网络，每秒复查一次，最多额外等待 30 秒。串流稳定至少 30 秒后再次断线，重试次数重新计算。

- `INITIAL` 用于用户主动发起的首次连接。
- `RETRY_QUERY` 用于启动请求发出前的临时网络错误。主机空闲时可启动目标应用，有其他应用运行时停止恢复。
- `RESUME` 用于启动请求已发出或已有会话的情况。仅恢复同一应用，避免重复启动或退出其他游戏。

RTSP 握手和控制通道建立可结合端口标志判断网络错误。音视频建立阶段可能没有端口标志，按明确的网络错误码判断。通用错误 `-1` 在音视频阶段可能来自解码器，不自动重试。配对、证书和会话已结束等错误需要分别处理。

## 手动回归路径

1. 实体鼠标按住左键拖动时轻点触控板。等待点击结束，拖动应持续到实体鼠标松开。
2. 触控板长按进入拖动后拉下通知栏，确认主机立即松开。三指轻点后在 300 毫秒内再单击，键盘只切换一次。
3. 按住 `Ctrl + Alt + Shift + M`，拔出无关输入设备，再松开组合键，菜单应只打开一次。
4. 选择保持连接，分别打开全键盘和按键编辑器后切到后台。返回时检查画面、音频和主机光标移动，并复测原本已解除捕获的情况。
5. 在测试环境下分别验证主机查询超时、握手失败和音视频通道超时。检查重试次数、手动取消及主机改为运行其他应用时的行为。结束后恢复原偏好。

构建及自动化测试命令见 [构建与验证](build-and-preview.md)。
