# Miuix 玻璃与渲染

- `miuix-material` 提供着色器能力检测和材质定义，`miuix-glass` 提供玻璃表面和控件。新增玻璃或模糊效果时复用 Miuix API，继续保留关闭选项或渲染能力不足时的普通界面路径。[材质](https://compose-miuix-ui.github.io/miuix/zh_CN/guide/material) · [玻璃表面](https://compose-miuix-ui.github.io/miuix/zh_CN/guide/glass)
- 顶栏采样沿用 `MoonlightPage` 的正文层。`layerBackdrop` 放在内容内边距和安全区缩进之外，使用不透明的主题底色。使用 `GlassTopAppBar` 内置渐进模糊时，同一区域只做一层模糊。新增采样整页的玻璃弹窗时，将弹窗宿主放在它采样的图层之外，避免自采样。[Mishka Glass 迁移指南](https://github.com/YuKongA/Mishka/blob/main/docs/miuix-glass-migration.md)
- 将封面解码和耗时计算放在主线程之外。仅影响尺寸、位置或绘制的高频状态，在布局或绘制阶段读取，例如在 `graphicsLayer { }` 中读取动画透明度，减少整页重组。排查卡顿时，在同一实体机和相同操作路径上比较，以设备刷新率对应的帧预算为依据，例如 120 Hz 的帧间隔约为 8.3 ms。[Mishka UI 规范](https://github.com/YuKongA/Mishka/blob/main/docs/ui-guidelines.md)
