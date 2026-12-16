# Miuix 玻璃与渲染

- `miuix-material` 提供着色器能力检测和材质定义，`miuix-glass` 提供玻璃表面和控件。新增玻璃或模糊效果时复用 Miuix API，继续保留关闭选项或渲染能力不足时的普通界面路径。[材质](https://compose-miuix-ui.github.io/miuix/zh_CN/guide/material) · [玻璃表面](https://compose-miuix-ui.github.io/miuix/zh_CN/guide/glass)
- 顶栏采样沿用 `AppPage` 调用的 `MiuixPage` 的正文层。`layerBackdrop` 放在内容内边距和安全区缩进之外，使用不透明的主题底色。使用 `GlassTopAppBar` 内置渐进模糊时，同一区域只做一层模糊。新增采样整页的玻璃弹窗时，将弹窗宿主放在它采样的图层之外，避免自采样。[Mishka Glass 迁移指南](https://github.com/YuKongA/Mishka/blob/main/docs/miuix-glass-migration.md)
- 将封面解码和耗时计算放在主线程之外。仅影响尺寸、位置或绘制的高频状态，在布局或绘制阶段读取，例如在 `graphicsLayer { }` 中读取动画透明度，减少整页重组。排查卡顿时，在同一实体机和相同操作路径上比较，以设备刷新率对应的帧预算为依据，例如 120 Hz 的帧间隔约为 8.3 ms。[Mishka UI 规范](https://github.com/YuKongA/Mishka/blob/main/docs/ui-guidelines.md)

## 顶栏与串流菜单的区别

| 场景 | 启用条件 | 关闭或不可用时 |
| --- | --- | --- |
| [页面顶栏](../../app/src/main/java/com/limelight/ui/miuix/MoonlightUi.kt) | Android 13 及以上、界面模糊开启、支持运行时着色器 | 普通顶栏。Android 12 也走这条路径 |
| [串流菜单](../../app/src/main/java/com/limelight/ui/miuix/StreamMenu.kt) | 系统允许跨窗口模糊、菜单透明度大于 0、模糊度大于 0 | 保留菜单和透明度，模糊半径归零 |

[InterfaceOptions.kt](../../app/src/main/java/com/limelight/ui/miuix/InterfaceOptions.kt) 读取页面模糊偏好。玻璃顶栏启用后固定使用渐进模糊。串流菜单在「菜单外观」中独立调节透明度（0–80%）和模糊度（0–100%）。透明度为 0 或系统不允许跨窗口模糊时，模糊度滑块禁用。模糊度为 0 时仍可调节透明度。

视频由 `SurfaceView` 呈现。[StreamMenuBlurWindow.kt](../../app/src/main/java/com/limelight/ui/miuix/StreamMenuBlurWindow.kt) 使用独立透明窗口，跟随右侧菜单的实际宽度，不接收焦点和触摸。关闭菜单时先将模糊半径归零，随后释放窗口。

## 验证步骤

1. 在 Android 12 上打开设置并滚动，检查普通顶栏、返回键和系统栏对比度。再在支持着色器的设备上切换模糊和深色模式，检查顶栏收起过程。
2. 真实串流时打开「菜单外观」，依次测试透明度为 0、透明度非零且模糊度为 0、两者都非零。系统不支持跨窗口模糊时检查不可用提示。
3. 连续打开、关闭侧栏，并切到后台再回来。检查画面左侧没有额外遮罩，右侧没有模糊残留，触控能够恢复。输入相关检查见 [串流与输入](streaming.md)。
