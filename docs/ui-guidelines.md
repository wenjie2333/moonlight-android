# 界面规范

- 以 Miuix 官方 Demo 为设计参考。优先用现成的 Miuix 组件，其次在项目已有的 Compose 页面框架中组合 Miuix 组件。新增组件或修改主题、动效时，查阅对应的官方用法和 `../miuix-095-reference/example/` 中与当前依赖版本接近的实现。核对顶栏收起、返回按钮按压态、分组卡片、搜索、弹窗和滑块的样式。[官方指南](https://compose-miuix-ui.github.io/miuix/zh_CN/guide/getting-started) · [示例源码](https://github.com/compose-miuix-ui/miuix/tree/main/example) · [网页 Demo](https://compose-miuix-ui.github.io/miuix-wasmJs/)
- 主机页的设置入口在右上角。设置使用顶栏下方的 Miuix `SearchBar`，分组靠卡片和留白区分。界面设置单独成页，入口在「基础设置」底部。选项说明尽量在 411 dp 宽度下容纳于一行。检查子页面、弹窗与取消后的界面，避免落回旧样式或重新暴露已移除的帮助入口。
- 默认串流规格为 `1920 × 1080`、`60 fps`。分辨率选项显示具体像素尺寸，原生项标注「原生」。封面保持原始宽高比，参考 Melox 的带色渐变和模糊衔接标题。[Melox](https://github.com/Inefy-03/Melox)
- 外观设置包含动态取色和模糊效果。模糊效果默认开启，开启时顶栏使用渐进模糊。自定义卡片、按钮和胶囊形状沿用库内形状，需要手动绘制时优先使用 `miuix-squircle` 并遵循 `LocalSquircleEnabled`。预测性返回保留 Miuix 与 AOSP 两种样式，动画圆角读取系统 `WindowInsets`。[平滑圆角](https://compose-miuix-ui.github.io/miuix/zh_CN/guide/squircle)
- 弹窗复用现有 Miuix 组件和 `DialogButtons`。长正文或选项列表限定在可用窗口高度内，让内容滚动、操作按钮保持可见。检查横屏、大字体和键盘打开时的高度，也要检查选项按下时的高亮范围与卡片边缘是否对齐。[Mishka UI 规范](https://github.com/YuKongA/Mishka/blob/main/docs/ui-guidelines.md)
