# 代码结构

Java 根包为 `net.luoshu.srps.neoforge`。当前节点、游戏进度、界面和注册按职责维护，不设置旧存档兼容包。

| 位置 | 职责 |
| --- | --- |
| `SrpsNeoForge`、`registry/SrpsRegistries` | 装配注册、菜单、命令和公共事件 |
| `registry/SrpsPaths`、`SrpsTriggers`、`SrpsAbilityNodes` | 命途、触发器与图节点定义；统一冻结于 SrpsRegistries |
| `system/path/content` | 内置节点参数、行为、说明、试玩预设及事件桥接 |
| `network` | 网络载荷、编码与收发，由主类显式注册 |
| `config` | `PathUiConfig` 与 `PathAbilityConfig` 的 ModConfigSpec 定义，由主类显式注册 |
| `registry/SrpsPathData` | 进度、来源配置、节点图、预设、接口成长与节点冷却 |
| `system/path/general/ability` | 节点契约、图模型、编辑校验、来源规则、执行、预设与接口成长 |
| `system/path/general/data` | 共享进度与编码，PathData 保留服务端线程检查和属性刷新 |
| `system/path/general/progression` | 升级、开启、主命途选择、属性与能量恢复 |
| `system/path/general/gameplay` | 公共事件、任务、奖励与战斗结算 |
| `system/path/general/command` | 命令和服务端操作入口 |
| `system/path/<命途英文名>` | 各命途已有奖励；虚无另有点数转化，技能树使用统一元数据入口 |
| `ui/overview` | 命途总览、详情页与点数来源说明 |
| `ui/energy` | 独立的虚数能配置菜单；目前仅提供页面与导航，配置项尚未接入 |
| `ui/tree` | 技能树菜单、等级节点、技能树画布与接口成长分支 |
| `ui/ability` | 能力编辑菜单、画布、节点编辑、框选、参数与预设 |
| `ui/theme`、`registry/SrpsUiThemes` | 与客户端无关的主题 Codec、NeoForge 同步数据包注册表 |
| `client/ui/PathUiSkin`、`PathThemeSettings` | 整套皮肤加载、Java 渲染器与原生 LDLib2 外观面板 |
| `ui/common` | 页面公共装配、状态绑定、操作按钮、下拉框与层级 |
| `ui/common/MainPageNavigation` | 命途主界面与虚数能配置页的左侧页签；默认入口仍为命途主界面 |
| `client/ui/MainPageTransition` | 主页面页签切换的 0.42 秒牵引展开：页签先伸出，旧内容右移淡出，新内容从所选页签高度向右及上下展开，标题先于主体淡入；外框固定，减少动效时直接切换 |
| `client` | 客户端显示与输入，client/ui 为公共视觉组件 |
| `client/hud` | `ImaginaryEnergyHud` 提供虚数能条绘制与主界面按钮入口；包内的 `EnergyHudEditor` 管理编辑草稿，`EnergyHudLayout` 处理拖动和缩放。位置与比例由 `PathUiConfig.ENERGY_HUD` 统一读写 |
| `entity/misc`、`registry/SrpsEntities` | 幻化实体的同步、碰撞、存档及实体类型注册 |
| `render/entity` | 实体渲染器，由客户端事件入口 PathClient 注册；幻化的生命周期和还原逻辑仍在 system/path/content |

## 节点依赖

UI 类按页面功能归属组织，菜单与其组件放在同一子包，具体分配如下：

| 子包 | 类与职责 |
| --- | --- |
| `overview` | `PathMenu`：总览与详情菜单、注册导航；`PathPointSources`：点数来源说明 |
| `tree` | `PathSkillTreeMenu`：技能树菜单；`PathSkillTreeUI`：等级主干与节点；`PathTreeCanvas`：画布缩放、拖动和定位；`PathInterfaceBranches`：接口成长分支与购买 |
| `ability` | `PathAbilityMenu`：编辑菜单装配；`PathAbilityCanvas`：来源接口、触发条件和连线；`PathAbilityGraphEditor`：节点列表、放置和编辑；`PathAbilitySelection`：框选、组拖动和剪贴板操作；`PathAbilityNodeSettings`：参数面板；`AbilityParameterFeedback`：参数可用状态；`PathAbilityPresetUI`：预设与分享码界面 |
| `common` | `PathUiSupport`：公共页面装配、状态绑定及操作按钮；`PathSelector`：下拉控件；`PathUiLayers`：浮窗层级 |

`PathUiSupport.finish` 统一加载样式、绑定页面缩放并装配声音与导航视觉；`state` 提供命途状态绑定；`enabled` 同步按钮可用状态；`action` 保留服务端点击、玩家状态检查和异常反馈。页面间跳转仍调用各自 Menu，公共支持类不负责菜单注册。上述四个方法从 `PathMenu` 原样提取，菜单 ID、资源位置、业务调用和页面表现保持不变。

PathNodeType 定义类型参数；PathNodeRegistry 在 ContentRegistry 的统一注册、冻结与身份检查之上提供节点实例编码，保留 ResourceLocation 标识语义。PathGraphNode 定义图上的校验、执行与编辑元数据。SrpsAbilityNodes 注册18种现有节点，新增定义不修改公共模型、参数面板或执行器。命途、触发器、节点均使用开放目录和稳定 ID；具体步骤见[内容注册框架](registration-framework.md)。

PathAbilitySources 管理来源规则、使用资格和状态清理；PathAbilityCircuits 负责服务端编辑校验和图提交；BuiltinAbilityEvents 将内置事件送入 PathAbilityExecution，由执行器分发注册节点；PathAbilityEffects 管理能量支付和次生效果保护。PathAbilityCircuitState 仅保留计数、积攒与独立节点冷却。接口成长方案由 PathInterfaceGrowthPlan 管理，服务端购买由 PathInterfaceGrowth 处理，UI 使用 PathInterfaceBranches。

## 数据边界

来源规则独立保存于 PathAbilitySourceConfig，对应 path_ability_sources 附件。图节点保存类型实例和布局，内置节点仍编码为 id、kind、x、y、preset；范围节点保留 range 参数；触发器未配置状态为 NONE。分享格式为 SRPS2，旧分享码不再接受。

旧词条、档位、购买时长、移动和吞噬空协议、长按购买、巡猎标记空链、攀援权限扩展、虫卵遗传附件与 Mixin、空风化效果已删除。旧自定义生物和物品及其资源已删除。传送锚点方块与物品通过 GeckoLib 共用模型、贴图和待机动画。幻化功能使用独立的 TransfiguredBlockEntity、SrpsEntities 和 TransfiguredBlockRenderer，复用原版方块模型与方块实体渲染器。命途奖励事件由 PathDefinition 的开放状态和事件函数控制装配，目前开放毁灭、巡猎、丰饶、存护、欢愉、开拓和智识；正常动物繁殖、原版物品奖励规则与通用实体交互仍属于命途玩法。

## 当前装配与调用链

- `SrpsNeoForge` 通过 `ModContainer.registerConfig` 注册 `config` 包中的客户端/服务端配置，调用 `SrpsRegistries`，注册 Menu、命令、战斗、奖励和能量恢复事件。`PathUiConfig` 使用 CLIENT 作用域及默认文件名 `srps-client.toml`；`PathAbilityConfig` 使用 SERVER 作用域及 `srps-abilities-server.toml`，保留按存档加载和服务端同步。
- `SrpsRegistries` 装配内容目录、玩家附件、声音、实体和属性；主类单独注册 `network/PathMovementSync`，数据注册不隐式装配网络。
- `BuiltinAbilityPresets` 定义试玩组合，通过 `PathAbilityPresets.storeMissing` 一次性补入缺失项；预设存档服务不依赖具体命途、触发器或样例内容。
- `PathGameplay` 按开放命途装配奖励。开拓登录记录当前维度，换维度给予首次奖励，玩家 tick 检查新群系；不再读取背包或计算每日持票奖励。
- Menu 和命令调用 progression/ability 服务，服务端检查资格、余额与图结构，再写入附件。客户端快捷键、HUD、配置页、剪贴板和视觉辅助位于 client。
- `BuiltinAbilityEvents` 连接伤害、血量变动及 `PathAbilityMovement` 汇总的已确认运动，统一调用注册触发入口。结果经节点冷却及目标合法性校验后执行。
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

当前仅开拓可玩，20级编辑能力并在选为主命途后执行。18种节点、三类触发器、共用判定及移动组合以[能力说明](dynamic-path-abilities.md)为准。其他八条命途的奖励、成长和技能树入口仍保留，不能将这些类的存在当成已开放功能。

`PathCommands` 提供菜单、查询、升级、主命途选择、试玩预设，以及受权限控制的点数/等级/能量调整和全开/重置。虚无转化命令入口保留，但服务端的命途开放校验阻止当前使用。编辑器提供连线、参数、框选、复制粘贴、撤销重做及预设；通用多数据边、循环调度和子图仍未实现。

结构梳理发现并校正了旧文档的八节点数量、network 包位置和已退役内容描述。本次沿用现有职责分层，没有为删除内容新增兼容层，也未调整节点费用、命途开放范围或移动机制。后续新功能应先落到上表已有职责模块，避免在注册器或 UI 内堆入玩法逻辑。

## 验证入口

正式资源在 src/main/resources，生成资源在 src/generated/resources；轻量检查在 src/test，游戏环境检查在 src/test/gameTest，辅助入口在 tools。build、run、logs、.gradle 是产物。

build 包含节点注册、当前数据往返、接口成长、输出包络和 UI 主题检查；包迁移同时编译 GameTest。服务端测试覆盖试玩执行、预设、来源配置隔离、预算重载和菜单结构。客户端专项只在必要且满足输入授权时运行，共用 UiTestInteractions，不再依赖旧专有技能测试。

维护约定见[项目结构技能](../.agents/skills/srps-project-structure/SKILL.md)、[验证技能](../.agents/skills/srps-project-verification/SKILL.md)和[节点注册理念](../.agents/skills/srps-node-registration/SKILL.md)。


## 构建与测试边界

正式源码只依赖 main 与外部依赖。轻量和游戏检查统一放在可删除的 src/test，测试装配脚本也随目录移除；普通 client/server/data 仅装载 main，专项运行才装载 gameTest。强制本地化检查迁至 tools/verification/java，使用独立 verification 源集，不进入发布包；节点注册与参数反馈检查由 testPathProgress 执行，不再混入本地化入口。build.gradle 管理正式构建，gradle/verification.gradle 管理强制检查，src/test/testing.gradle 管理可选测试。
