# 代码结构

Java 根包为 `net.luoshu.srps.neoforge`。当前节点、游戏进度、界面和注册按职责维护，不设置旧存档兼容包。

| 位置 | 职责 |
| --- | --- |
| `SrpsNeoForge`、`initial/SrpsInitial` | 装配注册、菜单、命令和公共事件 |
| `initial/SrpsAbilityNodes` | 只注册已开放节点，冻结目录并提供显式图适配 |
| `initial/SrpsPathData` | 进度、来源配置、节点图、预设、接口成长与节点冷却 |
| `path/general/ability` | 节点契约、图模型、编辑校验、来源规则、执行、预设与接口成长 |
| `path/general/data` | 共享进度与编码，PathData 保留服务端线程检查和属性刷新 |
| `path/general/progression` | 升级、开启、主命途选择、属性与能量恢复 |
| `path/general/gameplay` | 公共事件、任务、奖励与战斗结算 |
| `path/general/command` | 命令和服务端操作入口 |
| `path/<命途英文名>` | 各命途已有奖励和技能树入口；虚无另有点数转化 |
| `ui/overview` | 命途总览、详情页与点数来源说明 |
| `ui/tree` | 技能树菜单、等级节点、技能树画布与接口成长分支 |
| `ui/ability` | 能力编辑菜单、画布、节点编辑、框选、参数与预设 |
| `ui/common` | 页面公共装配、状态绑定、操作按钮、下拉框、层级与缩放配置 |
| `client` | 客户端显示与输入，client/ui 为公共视觉组件 |

## 节点依赖

UI 类按页面功能归属组织，菜单与其组件放在同一子包，具体分配如下：

| 子包 | 类与职责 |
| --- | --- |
| `overview` | `PathMenu`：总览与详情菜单、注册导航；`PathPointSources`：点数来源说明 |
| `tree` | `PathSkillTreeMenu`：技能树菜单；`PathSkillTreeUI`：等级主干与节点；`PathTreeCanvas`：画布缩放、拖动和定位；`PathInterfaceBranches`：接口成长分支与购买 |
| `ability` | `PathAbilityMenu`：编辑菜单装配；`PathAbilityCanvas`：来源接口、触发条件和连线；`PathAbilityGraphEditor`：节点列表、放置和编辑；`PathAbilitySelection`：框选、组拖动和剪贴板操作；`PathAbilityNodeSettings`：参数面板；`AbilityParameterFeedback`：参数可用状态；`PathAbilityPresetUI`：预设与分享码界面 |
| `common` | `PathUiSupport`：公共页面装配、状态绑定及操作按钮；`PathSelector`：下拉控件；`PathUiLayers`：浮窗层级；`PathUiConfig`：界面缩放配置 |

`PathUiSupport.finish` 统一加载样式、绑定页面缩放并装配声音与导航视觉；`state` 提供命途状态绑定；`enabled` 同步按钮可用状态；`action` 保留服务端点击、玩家状态检查和异常反馈。页面间跳转仍调用各自 Menu，公共支持类不负责菜单注册。上述四个方法从 `PathMenu` 原样提取，菜单 ID、资源位置、业务调用和页面表现保持不变。

PathNodeType 与 PathNodeRegistry 不依赖玩家、画布或初始注册器。SrpsAbilityNodes 根据 Kind.AVAILABLE 装配当前14个可执行类型，参数只保存 preset。图模型不能反向初始化该目录；结果分类属于图本身的拓扑规则。

PathAbilitySources 管理来源规则、使用资格和状态清理；PathAbilityCircuits 负责服务端编辑校验和图提交；PathAbilityExecution 订阅实际伤害事件并执行图；PathAbilityEffects 管理能量支付和次生效果保护。PathAbilityCircuitState 仅保留计数、积攒与独立节点冷却。接口成长方案由 PathInterfaceGrowthPlan 管理，服务端购买由 PathInterfaceGrowth 处理，UI 使用 PathInterfaceBranches。

## 数据边界

来源规则独立保存于 PathAbilitySourceConfig，对应 path_ability_sources 附件。图节点保存 id、kind、x、y、preset，范围节点另存 radius、event_center、exclude_self 参数；触发器未配置状态为 NONE。分享格式为 SRPS2，旧分享码不再接受。

旧词条、档位、购买时长、移动和吞噬空协议、长按购买、巡猎标记空链、攀援权限扩展、虫卵遗传附件与 Mixin、空风化效果已删除。项目自定义生物和物品已全部删除，不再保留实体/物品注册器、模型、动画、贴图和 GeckoLib 依赖。命途奖励事件由 PathType.ENABLED 控制装配，目前只开放开拓；正常动物繁殖、原版物品奖励规则与通用实体交互仍属于命途玩法。

## 当前装配与调用链

- `SrpsNeoForge` 注册客户端/服务端配置，调用 `SrpsInitial`，注册 Menu、命令、战斗、奖励和能量恢复事件。
- `SrpsInitial` 装配节点目录、玩家附件、声音、属性及 `PathMovementSync` 网络处理器。当前没有独立 network 包，也没有实体或物品注册入口。
- `PathGameplay` 按开放命途装配奖励。开拓登录记录当前维度，换维度给予首次奖励，玩家 tick 检查新群系；不再读取背包或计算每日持票奖励。
- Menu 和命令调用 progression/ability 服务，服务端检查资格、余额与图结构，再写入附件。客户端快捷键、HUD、配置页、剪贴板和视觉辅助位于 client。
- `PathAbilityExecution` 监听实际伤害；`PathAbilityMovement` 汇总已确认运动并触发同一执行器。结果经节点冷却及目标合法性校验后执行。
- `PathMovementSync` 同步临时承托与运动增量。`EntityMovementMixin`、`ServerPlayerMovementMixin`、`ServerMovementConnectionMixin` 服务于原版碰撞和运动确认，不是自定义生物实现，继续保留。

## 存储与资源清单

| 附件 | 内容 | 同步到客户端 |
| --- | --- | --- |
| `path_progress` | 命途余额、等级、选择与虚数能 | 是 |
| `path_history` | 首次发现和通用计数 | 否 |
| `path_interface_progress` | 接口成长 | 是 |
| `path_ability_sources` | 各来源触发器与条件 | 是 |
| `path_ability_designs` | 节点图 | 是 |
| `path_ability_circuit_state` | 每个动作节点的冷却 | 否 |
| `path_ability_presets` | 个人预设 | 否 |

以上附件均配置死亡复制；具体死亡时能量等字段处理仍由业务层负责。计数与积攒、运动样本和短期承托是瞬时运行状态。删除车票后不再写入或读取其每日计数，通用历史计数结构仍供蛋糕等奖励使用。

正式资源包括三份 LSS、语言、命途标志、节点与触发器贴图、HUD、声音，以及能力伤害类型和标签；元数据模板位于 `src/main/templates`。`src/generated/resources` 是预留生成目录，当前不存在。实体模型、实体动画、物品模型及对应贴图已删除。

## 功能边界与维护入口

当前仅开拓可玩，20级编辑能力并在选为主命途后执行。14种节点、三类触发器、两项条件和移动组合以[能力说明](dynamic-path-abilities.md)为准。其他八条命途的奖励、成长和技能树入口仍保留，不能将这些类的存在当成已开放功能。

`PathCommands` 提供菜单、查询、升级、主命途选择、试玩预设，以及受权限控制的点数/等级/能量调整和全开/重置。虚无转化命令入口保留，但服务端的命途开放校验阻止当前使用。编辑器提供连线、参数、框选、复制粘贴、撤销重做及预设；通用多数据边、循环调度和子图仍未实现。

结构梳理发现并校正了旧文档的八节点数量、network 包位置和已退役内容描述。本次沿用现有职责分层，没有为删除内容新增兼容层，也未调整节点费用、命途开放范围或移动机制。后续新功能应先落到上表已有职责模块，避免在注册器或 UI 内堆入玩法逻辑。

## 验证入口

正式资源在 src/main/resources，生成资源在 src/generated/resources；轻量检查在 src/test，游戏环境检查在 src/gameTest，辅助入口在 tools。build、run、logs、.gradle 是产物。

build 包含节点注册、当前数据往返、接口成长、输出包络和 UI 主题检查；包迁移同时编译 GameTest。服务端测试覆盖试玩执行、预设、来源配置隔离、预算重载和菜单结构。客户端专项只在必要且满足输入授权时运行，共用 UiTestInteractions，不再依赖旧专有技能测试。

维护约定见[项目结构技能](../.agents/skills/srps-project-structure/SKILL.md)、[验证技能](../.agents/skills/srps-project-verification/SKILL.md)和[节点注册理念](../.agents/skills/srps-node-registration/SKILL.md)。
