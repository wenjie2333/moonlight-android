# 界面规范

- 以 Miuix 官方 Demo 为设计参考。优先用现成的 Miuix 组件，其次在项目已有的 Compose 页面框架中组合 Miuix 组件。新增组件或修改主题、动效时，查阅对应的官方用法和 [当前依赖版本的示例](https://github.com/compose-miuix-ui/miuix/tree/v0.9.5-rc04/example)。核对顶栏收起、返回按钮按压态、分组卡片、搜索、弹窗和滑块的样式。[官方指南](https://compose-miuix-ui.github.io/miuix/zh_CN/guide/getting-started) · [示例源码](https://github.com/compose-miuix-ui/miuix/tree/main/example) · [网页 Demo](https://compose-miuix-ui.github.io/miuix-wasmJs/)
- 主机页的设置入口在右上角，添加电脑使用右下角的蓝色圆形按钮。设置使用顶栏下方的 Miuix `SearchBar`，分组靠卡片和留白区分。界面设置单独成页，入口在「基础设置」底部。「关于」位于设置页底部。选项说明尽量在 411 dp 宽度下容纳于一行。检查子页面、弹窗与取消后的界面，避免落回旧样式或重新暴露已移除的帮助入口。
- 默认串流规格为 `1920 × 1080`、`60 fps`。分辨率选项显示具体像素尺寸，原生项标注「原生」。封面保持原始宽高比，参考 Melox 的带色渐变和模糊衔接标题。[Melox](https://github.com/Inefy-03/Melox)
- 外观设置包含动态取色和模糊效果。支持运行时着色器的 Android 13 及以上设备默认开启顶栏渐进模糊，具体条件见 [玻璃与渲染](miuix-glass.md)。自定义卡片、按钮和胶囊形状沿用库内形状，需要手动绘制时优先使用 `miuix-squircle` 并遵循 `LocalSquircleEnabled`。预测性返回保留 Miuix 与 AOSP 两种样式，动画圆角读取系统 `WindowInsets`。[平滑圆角](https://compose-miuix-ui.github.io/miuix/zh_CN/guide/squircle)
- 弹窗复用现有 Miuix 组件和 `DialogButtons`。长正文或选项列表限定在可用窗口高度内，让内容滚动、操作按钮保持可见。检查横屏、大字体和键盘打开时的高度，也要检查选项按下时的高亮范围与卡片边缘是否对齐。[Mishka UI 规范](https://github.com/YuKongA/Mishka/blob/main/docs/ui-guidelines.md)

## 串流侧栏

[StreamMenu.kt](../app/src/main/java/com/limelight/ui/miuix/StreamMenu.kt) 将侧栏固定在屏幕右侧，宽度为可用宽度的 40%。选项按两列排列，图标放在文字左侧。一级菜单顶部显示时间和设备状态，二级页面左上角返回、标题居中。编辑菜单时左上角取消，右上角保存，检查排序和隐藏状态在重新打开后是否保留。

- 「显示」集中调整分辨率、帧率、HDR 和码率。使用「应用并重连」应用到本次串流。验证预设、原生和自定义分辨率之间的切换，即使像素尺寸相同也要保留所选来源。
- 「鼠标模式 → 虚拟鼠标灵敏度」分别调节 X、Y 轴。检查菜单返回后触控板的移动方向和速度。
- 「全键盘」用于输入完整键盘键位，「虚拟按键」使用自定义布局，「虚拟手柄」负责游戏手柄操作。编辑虚拟按键时直接操作当前布局，按下反馈只变灰。

先用 [Debug 模拟入口](build-and-preview.md) 检查横屏、深浅色、侧栏过渡及选项按压范围。后台恢复与主机实际输入按 [串流回归路径](streaming.md) 复测。
