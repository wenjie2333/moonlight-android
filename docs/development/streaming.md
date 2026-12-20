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

## 音频协商与输出

[AudioSettings](../../app/src/main/java/com/limelight/binding/audio/AudioSettings.kt) 保存会话选择。每次启动或恢复连接时，`NvConnection` 根据主机的 `FsCapabilityVersion` 和 Android 音频输出能力生成同一份 `AudioPlan`，供 HTTP 启动请求和 JNI 使用。普通主机沿用 Opus。Foundation 主机拒绝直通并返回 RTSP 415 时，恢复生成 SDP 前的包长与加密标记，改用 Opus 重试一次。

[prepareAuraCore](../../gradle/aura-core.gradle) 将 Common C 源码和头文件复制到 `app/build/generated/aura-core`，使用 PATH 中的 Git 应用[音频补丁](../../gradle/aura-core.patch)，接入[音频协议](../../app/src/main/jni/moonlight-core/audio_protocol.c)。更新子模块后若补丁应用失败，检查结构体、SDP 和接收缓冲区。原生层和 JNI 必须使用相同的生成头文件。7.1.4 使用 8 个 Opus 流，其中 4 个是耦合流。直通使用 5 ms PCM 或 32 ms AC-3 / E-AC-3 帧，在 JNI 绕过 Opus 解码。

[AudioRecovery](../../app/src/main/java/com/limelight/binding/audio/AudioRecovery.kt) 在音轨失效或连续三次写入失败后请求重建。重建后仍失败或连续四次收到无效负载时，Game 仅对当前串流使用立体声 Opus 重连一次。输出路由回调只标记变化，重建工作在解码线程两次写入之间完成。

[单元测试](../../app/src/test/java/com/limelight/binding/audio/AudioSettingsTest.kt) 检查选型、备份、帧校验和 IEC 封装。[设备测试](../../app/src/androidTest/java/com/limelight/binding/audio/AudioOutputDeviceTest.kt) 检查 Android 音轨和静音恢复。运行[原生回归](../../app/src/test/native/audio_protocol_test.c) 前先构建 Debug 包。在仓库根目录执行以下 PowerShell 命令，按目标设备修改序列号。ARM64 使用 `arm64-v8a` 和 `aarch64`。

```powershell
$serial = 'emulator-5554'
$abi = 'x86_64'
$arch = 'x86_64'
$core = 'app/src/main/jni/moonlight-core'
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { 'E:/Android/SDK' }
$clang = "$sdk/ndk/28.2.13676358/toolchains/llvm/prebuilt/windows-x86_64/bin/clang.exe"
& $clang "--target=$arch-linux-android31" -DHAS_SOCKLEN_T=1 -DLC_ANDROID -DHAVE_CLOCK_GETTIME=1 `
    -Iapp/build/generated/aura-core "-I$core" "-I$core/opus/include" "-I$core/moonlight-common-c/enet/include" `
    "-I$core/moonlight-common-c/nanors" "-I$core/moonlight-common-c/nanors/deps/obl" `
    app/src/test/native/audio_protocol_test.c "$core/audio_protocol.c" app/build/generated/aura-core/SdpGenerator.c `
    "$core/opus/$abi/libopus.a" -lm -o app/build/audio_protocol_test
if ($LASTEXITCODE) { throw 'NDK 编译失败' }
adb -s $serial push app/build/audio_protocol_test /data/local/tmp/aura_audio_protocol_test
if ($LASTEXITCODE) { throw '测试程序传输失败' }
adb -s $serial shell "chmod 700 /data/local/tmp/aura_audio_protocol_test && /data/local/tmp/aura_audio_protocol_test"
```

原生回归使用项目的 libopus 编解码 12 声道信号，并模拟 RTSP 拒绝直通。实机联调时另需核对功放显示的格式、逐声道定位、耳机空间音频状态及进出后台的声音恢复。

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

首次进入串流时，[StreamSessionSettings](../../app/src/main/java/com/limelight/streaming/StreamSessionSettings.kt) 读取全局串流参数。断开回到应用列表（`AppView`）后，再次启动同一主机上的任意应用时，沿用临时参数、虚拟按键显隐、缩放和画面位置。应用列表和串流页重建时通过实例状态恢复。返回主机列表（`PcView.onResume`）时清除临时参数，下次串流重新读取全局设置。不同主机之间不共享参数。

「显示 → 应用并重连」在侧栏退出动画结束后请求恢复原应用，无需开启自动重连。分辨率、帧率和当前网络所用的码率只更新临时参数，不写回全局显示设置。启用移动数据独立码率时，重连按当前网络选择对应的码率。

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
6. 关闭自动重连，在侧栏修改帧率和码率并应用。切换鼠标模式，断开返回应用列表，再进入串流，检查临时参数是否保留。再次断开并返回主机列表，重新进入串流，确认使用全局设置。用[会话恢复测试](../../app/src/androidTest/java/com/limelight/streaming/StreamSessionSettingsDeviceTest.kt) 和[页面返回测试](../../app/src/androidTest/java/com/limelight/InterfaceParityDeviceTest.kt) 检查状态恢复、主机隔离和重置时机。

构建及自动化测试命令见 [构建与验证](build-and-preview.md)。
