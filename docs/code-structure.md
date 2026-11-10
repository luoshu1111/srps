# 代码结构

Java 根包为 `net.luoshu.srps.neoforge`。当前节点、游戏进度、界面和注册按职责维护，不设置旧存档兼容包。

| 位置 | 职责 |
| --- | --- |
| `SrpsNeoForge`、`initial/SrpsInitial` | 装配注册、菜单、命令和公共事件 |
| `initial/SrpsAbilityNodes` | 只注册已开放节点，冻结目录并提供显式图适配 |
| `initial/SrpsPathData` | 进度、来源配置、节点图、预设、接口成长与输出预算 |
| `path/general/ability` | 节点契约、图模型、编辑校验、来源规则、执行、预设与接口成长 |
| `path/general/data` | 共享进度与编码，PathData 保留服务端线程检查和属性刷新 |
| `path/general/progression` | 升级、开启、主命途选择、属性与能量恢复 |
| `path/general/gameplay` | 公共事件、任务、奖励与战斗结算 |
| `path/general/command` | 命令和服务端操作入口 |
| `path/<命途英文名>` | 各命途已有奖励、对象定义和技能树入口 |
| `ui` | 带 Player 的 Menu、画布、参数、预设与接口成长分支 |
| `client` | 客户端显示与输入，client/ui 为公共视觉组件 |

## 节点依赖

PathNodeType 与 PathNodeRegistry 不依赖玩家、画布或初始注册器。SrpsAbilityNodes 装配八个可执行类型，参数只保存 preset。图模型不能反向初始化该目录；结果分类属于图本身的拓扑规则。

PathAbilitySources 管理来源规则、使用资格和状态清理；PathAbilityCircuits 负责服务端编辑校验和图提交；PathAbilityExecution 订阅实际伤害事件并执行图；PathAbilityEffects 管理能量支付和次生效果保护。PathAbilityCircuitState 仅保留计数、积攒、输出和接收预算。接口成长方案由 PathInterfaceGrowthPlan 管理，服务端购买由 PathInterfaceGrowth 处理，UI 使用 PathInterfaceBranches。

## 数据边界

来源规则独立保存于 PathAbilitySourceConfig，对应 path_ability_sources 附件。图节点只保存 id、kind、x、y、preset；触发器未配置状态为 NONE。分享格式为 SRPS2，旧分享码不再接受。

旧词条、档位、购买时长、移动和吞噬空协议、长按购买、巡猎标记空链、攀援权限扩展、虫卵遗传附件与 Mixin、空风化效果已删除。当前仍有实际实现的实体、物品和命途奖励保持独立，奖励事件由 PathType.ENABLED 控制装配。

## 验证

正式资源在 src/main/resources，生成资源在 src/generated/resources；轻量检查在 src/test，游戏环境检查在 src/gameTest，辅助入口在 tools。build、run、logs、.gradle 是产物。

build 包含节点注册、当前数据往返、接口成长、输出包络和 UI 主题检查；包迁移同时编译 GameTest。服务端测试覆盖试玩执行、预设、来源配置隔离、预算重载和菜单结构。客户端专项只在必要且满足输入授权时运行，共用 UiTestInteractions，不再依赖旧专有技能测试。

维护约定见[项目结构技能](../.agents/skills/srps-project-structure/SKILL.md)、[验证技能](../.agents/skills/srps-project-verification/SKILL.md)和[节点注册理念](../.agents/skills/srps-node-registration/SKILL.md)。
