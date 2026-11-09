# 项目协作约定

- 项目技能与结构规范在本仓库内独立维护；执行时不依赖其他项目的目录、技能文件或规范链接。

- 整理文件路径或代码职责结构时，阅读 `.agents/skills/srps-project-structure/SKILL.md`；仅应用结构规范，不借此改动玩法设计或 UI。
- 验证代码、资源或构建改动，或排查构建环境时，阅读 `.agents/skills/srps-project-verification/SKILL.md`；仅技能和文档改动做静态检查即可。
- 新增、重画或扩充触发器、条件、能力节点及词条像素图标时，阅读 `.agents/skills/srps-pixel-icons/SKILL.md`，沿用现有冰银金色像素风；每个图标只维护基础图，明暗和选框在界面统一处理。

- 修改能力节点图的展开、连线参数滑块、动态费用、接口成长/分支配平或首帧布局时，阅读 `.agents/skills/srps-ability-graph/SKILL.md`；分支数量、位置和奖励分布按命途方案调整，不将当前默认分布写成固定规范。
- 新增或修改任何列表类图标、悬浮描述框或说明文案时，阅读 `.agents/skills/srps-list-tooltips/SKILL.md`；文案禁止括号堆解释、重复限定和无关提示，能用短句说清就直接写。描述框必须兼容图标间切换的延迟隐藏与连续显示，技能展开档位、横纵列表和网格均适用，不得只处理添加节点界面。

- UI 优先使用 LDLib2，以 Java 构建组件与交互、LSS 管理布局和外观。优先评估现成组件、绑定、Menu 工厂，确有需要再自行实现。
- 新增或修改任何 UI 时，必须阅读 `.agents/skills/srps-ui-style/SKILL.md`，强制统一大页面、悬浮窗、小框、按钮、等级/节点图标、参数节点、布局与其他组件外观；主题集中于 `path_theme.lss`，不得在子页面另造样式。`build/check` 的 `verifyUiTheme` 不得绕过。
- 开始 UI 工作前，阅读 `docs/ldlib2-ui-guide.md` 和官方指南：https://low-drag-mc.github.io/LowDragMC-Doc/zh/ldlib2/ui/agent_guide.html 。
- 用户已明确 LDLib2 为项目前置；当前构建是否已接入、具体版本和 API 仍需检查。不要将研究目录里的源码等同于项目实际依赖。
- 本项目 Minecraft 1.21.1、NeoForge、Java 21。文档可能包含较新版本功能，编写代码时以实际依赖的源码和编译结果为准。
- 涉及命途选择、技能解锁、资源消耗等服务端状态的 UI，优先采用带 Player 的 Menu UI；服务端重新校验操作条件。客户端显示和按钮禁用不能替代校验。
- 出于兼容性原因，减少 Mixin 的使用，非必要不使用。
- 新增代码注释遵循项目约定：仅在 public 完整类前加简短一行；复杂内部类可加一行中文说明，不新增方法、字段或方法体内注释。
