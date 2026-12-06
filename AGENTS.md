# Moonlight Miuix 开发指南

## 工作范围

- 当前项目基于官方 `moonlight-stream/moonlight-android`。Windows 工作区里，先从 `E:\Android\moon\.deps\moonlight-official` 运行 `git status --short` 确认修改位置。外层 `E:\Android\moon` 是另一个 V+ 工作树，保留其已有改动。
- UI 迁移优先复用原版的主机发现、配对、应用列表、串流和设置读写逻辑。修改设置时核对已有键、值类型和默认值，兼顾已保存的偏好和首次启动。

## 工作流程

- 范围明确、风险较低的改动，核对相关代码后直接实现。只有歧义会实质影响结果，或操作需要额外授权时，才提出对应的问题。
- 让改动集中在本次需求，保留工作树中已有的修改。注释用来解释不明显的约束和上游行为，保留许可证头、工具指令和生成标记。临时验证产物放在仓库的忽略目录或系统临时目录。
- 引入、复制或改编外部代码时，同步记录用了哪些代码、上游项目链接及其在本项目中的用途。能确认时附上原文件路径、版本或提交及许可证。[上游来源清单](docs/upstream-sources.md)
- 用户要求提交时，先查看暂存区和工作树差异，只暂存本次改动。提交说明使用前缀加中文摘要，例如 `fix: 修复深色模式下的状态栏图标` 或 `docs: 补充预览验证步骤`。

## 代码位置

下表的文件都位于 `app/src/main/java/com/limelight/ui/miuix/`。

| 文件 | 用途 |
| --- | --- |
| `MoonlightUi.kt` | 公用主题、页面框架、顶栏与弹窗按钮 |
| `LibraryUi.kt`、`AddHostUi.kt` | 主机列表、主机应用列表和手动添加主机 |
| `SettingsUi.kt`、`SearchableList.kt` | 设置页面与列表搜索 |
| `InterfaceSettingsActivity.kt`、`InterfaceOptions.kt` | 界面设置子页、外观选项和偏好读写 |
| `PredictiveActivityBack.kt` | 预测性返回手势和动画 |
| `GameCover.kt` | 游戏封面与标题区域的过渡 |

设置定义见 `app/src/main/res/xml/preferences.xml`，串流默认值同时查看 `preferences/PreferenceConfiguration.java`（位于 `app/src/main/java/com/limelight/`）。新增界面文案时同步维护 `app/src/main/res/values/strings_miuix.xml` 和 `app/src/main/res/values-zh-rCN/strings_miuix.xml`。

## 专项文档

按本次改动查阅对应文档。

- 页面布局、设置、弹窗与手势见 [界面规范](docs/ui-guidelines.md)。
- 顶栏模糊、玻璃弹窗与 Compose 渲染见 [Miuix 玻璃与渲染](docs/miuix-glass.md)。
- Gradle、Compose Preview 与实体机验证见 [构建与验证](docs/build-and-preview.md)。
