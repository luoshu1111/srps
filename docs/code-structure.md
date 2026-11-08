# 代码结构

Java 根包为 `net.luoshu.srps.neoforge`。项目按职责组织代码，以命途模块、`initial` 注册入口和客户端隔离为基础。结构规范与配套技能均由本仓库维护。

## 职责入口

| 位置 | 职责 |
| --- | --- |
| `SrpsNeoForge` | 模组装配入口，显式连接对象注册、网络、菜单和公共玩法事件 |
| `initial` | 各类对象与 Attachment 注册，`SrpsInitial`统一装配；不承担网络协议和玩法执行 |
| `network` | 自定义网络协议与处理器注册，服务端重新校验操作条件 |
| `path/general/PathType` | 九命途标识 |
| `path/general/data` | 共享状态、编码与数据访问；`PathData`保留服务端线程检查、开启补判和属性刷新 |
| `path/general/progression` | 点数、升级、开启、主命途选择、等级属性、虚数能恢复及背离惩罚 |
| `path/general/gameplay` | 公共事件装配、任务、奖励、战斗结算与触发检查 |
| `path/general/talent` | 共享词条规则、存档、装配、购买、时长和运行效果；具体边界见下文 |
| `path/<命途英文名>` | 对应命途的奖励、词条、专有效果与技能树入口 |
| `ui` | 带玩家与服务端状态的 Menu、共享技能树和能力画布 |
| `client` | 客户端输入与显示；`client/hud`放 HUD，`client/ui`放视觉辅助 |
| `mixin` | 现有必要注入及访问接口 |

仅存在独立职责时拆包，不增加泛用 `tool`、`util` 或空层级。带服务端状态的 Menu 保留在 `ui`，不能仅因类名含 UI 就移入 `client`。

## 本次迁移

| 原位置或职责 | 当前归属 |
| --- | --- |
| `player/PathCombat` | `path/general/gameplay/PathCombat` |
| `player/PathNodeAttributes` | `path/general/progression/PathNodeAttributes` |
| `player/ImaginaryEnergyRecovery` | `path/general/progression/ImaginaryEnergyRecovery` |
| `player/WeatheringCurseEffect` | `path/general/progression/WeatheringCurseEffect` |
| `initial/SrpsDevourNetwork` | `network/SrpsDevourNetwork`，由主类显式注册 |
| `PathData`中的 Attachment 定义和注册 | `initial/SrpsPathData`，调用方通过该类取得 Attachment |
| `src/test`中的`path/PathProgressChecks` | `path/general/data/PathProgressChecks`，Gradle 入口同步迁移 |

迁移保留注册 ID、网络 ID、存档键、Codec、同步和死亡复制策略，以及事件执行条件。`PathData.get/set`等数据访问方法不变；直接访问旧注册字段的 Java 调用方应改为 `SrpsPathData`。

## 词条模块的依赖边界

| 类 | 职责与依赖 |
| --- | --- |
| `PathTalentRules` | 支持命途、专长、档位、价格、等级门槛及接口规则；只依赖命途与词条定义，不访问玩家、Attachment 或事件总线 |
| `PathTalentLoadout` | 已购档位与装配存档、旧版数据迁移和编码；默认专长从 `PathTalentRules`取得，不再依赖事件处理类 |
| `PathTalentDurations` | 已购时长节点的数据约束、存档与网络编码 |
| `PathTalentDurationUpgrades` | 查询时长收益、校验升级条件、扣除点数并更新时长数据 |
| `PathDetectorTalents` | 玩家词条查询、购买与装配校验、检测窗口、属性刷新及每刻事件；共用 `PathTalentRules`中的静态规则 |
| `PathTalentPurchases` | 长按购买会话、心跳、取消和完成提交 |

原 `PathDetectorTalents`中的静态规则方法迁往 `PathTalentRules`；原 `PathTalentDurations`中的 `owned/index/price/seconds/purchase`迁往 `PathTalentDurationUpgrades`。调用方直接使用新的职责类，不保留重复代理入口。数据 Codec、购买条件、扣款顺序与计算公式保持原样。

## 源码与验证

正式资源位于 `src/main/resources`，元数据模板位于 `src/main/templates`；`src/generated/resources`由数据生成器维护。轻量检查放 `src/test`，依赖游戏环境的检查放 `src/gameTest`，仓库开发工具放 `tools`。`build`、`run`、`logs`和`.gradle`属于产物或运行状态。

结构迁移后检查 Java 包与目录一致、旧引用消失，并执行：

```powershell
.\build-local.ps1 build compileGameTestJava --offline --console=plain
.\build-local.ps1 runGameTestServer --offline --console=plain
```

构建包含 `testPathProgress`轻量检查。GameTest 编译通过与实际服务端运行通过需分别记录；这些检查不能替代客户端游戏内 UI 验证。完整约定见[项目结构 skill](../.agents/skills/srps-project-structure/SKILL.md)。
