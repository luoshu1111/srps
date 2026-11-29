---
name: srps-project-structure
description: 整理命途模拟 srps 的文件路径、Java 包与代码职责结构时使用；不用于修改玩法设计、UI 外观或交互。
---

# 项目路径与代码结构

本技能定义 srps 的路径定位、职责划分、注册组织、端侧隔离和迁移验证规则。所需项目约定与配套技能均保存在本仓库，用户指令与本地 [AGENTS.md](../../../AGENTS.md) 优先。

srps 使用 LDLib2，注释与 Mixin 约定按本地 AGENTS.md 执行。结构整理沿用当前代码风格，不额外要求全局 var 转换或统一注册字段名。

## 定位与范围

- 从包含 build.gradle 与 src 的工作区根目录执行命令；先查看已有改动，再确定迁移范围。文档链接相对所在文档解析，不写死盘符、用户名或缓存目录。
- 版本与依赖以 build.gradle、gradle.properties 和 gradle/wrapper/gradle-wrapper.properties 为准。构建工具定位与验证任务见[构建验证技能](../srps-project-verification/SKILL.md)。
- 文档中的类已移动时先搜索当前实现，不按过时路径重建同名类。职责入口见[代码结构](../../../docs/code-structure.md)，以实际源码为准。

## 组织规则

- 保留根包 net.luoshu.srps.neoforge；Java 包名使用小写，目录与 package 声明逐段一致。类名保持有意义的英文，不因单纯路径整理改动注册 ID、语言键、网络 ID、存档键或资源位置；用户明确要求删除退役系统时，连同其注册和持久化结构一并删除，不建立兼容包。
- 先寻找现有职责模块，避免新增含义不明的 tool、util 或重复实现。只在存在独立职责时拆包，不为单个小类建立多层空架构。
- registry 按注册对象类别集中注册，由 SrpsRegistries 装配并保留主类统一入口；沿用现有 Srps 类名和注册字段。network 放网络协议与处理器，由主类显式注册，数据注册不隐式装配网络。
- config 集中放 ModConfigSpec 配置定义，由主类通过 ModContainer.registerConfig 显式注册；保持配置作用域、文件名、键名和默认值。配置界面仍在 client/ui，来源规则等存档模型仍归所属系统。
- client 放客户端行为，client/hud 放 HUD，client/ui 放客户端视觉辅助。带服务端状态的 Menu 与共享 UI 继续位于 ui，不因名称含 UI 就搬到 client。
- 自定义实体按职责放 entity/misc、entity/mob；实体渲染器放 render/entity，模型按需放 render/entity/model。实体类型由 registry/SrpsEntities 注册，渲染器在客户端事件入口注册。事件监听随所属模块维护，不能仅因使用事件总线就放入统一 event 包；system/event 仅在存在独立事件玩法系统时使用。
- system/path/<命途英文名> 放命途专属实现；system/path/general 根目录保留 PathType、PathDefinition 和内容目录契约。共享状态放 data，成长、命途点数、升级与开启放 progression，玩法事件与奖励放 gameplay，命令放 command，当前节点契约、图编辑与执行放 ability；不保留退役系统的解码包。
- 正式资源在 src/main/resources，元数据模板在 src/main/templates；数据生成产物在 src/generated/resources，由生成器维护。build、run、logs、.gradle 是产物或运行状态，不作为源码整理。
- src/test 保留轻量检查，src/test/gameTest 保留依赖游戏环境的检查，tools 放仓库开发工具；不将这些类混入主源码。
- docs 放维护文档，docs/for-human 放设计资料；搬迁时同步链接。项目本地 skill 放 .agents/skills/<skill-name>/SKILL.md。

## 职责与依赖

- 复用现有服务入口，不因缩短代码绕过服务端校验、扣款或同步。例如 PathData 保留服务端线程检查、开启补判和属性刷新，Attachment 定义归 SrpsPathData。
- 静态规则与数据编码不依赖玩家事件处理器或初始注册器。PathAbilitySources 管理当前来源规则，PathAbilityExecution 执行已开放节点；PathAbilitySourceConfig 独立保存来源规则，不依赖词条装备。SrpsPaths、SrpsTriggers、SrpsAbilityNodes 集中声明现行内容，system/path/content 封装内置节点和事件桥接，退役附件、监听、空服务和资源同步移除。
- 移动事件处理代码前核对注解订阅和显式 addListener 的来源、总线、优先级与注册次数，保留原事件时序，避免同一监听器重复注册。
- 公共数据、注册、网络和服务端逻辑不新增客户端类依赖；仅客户端使用的行为保持在客户端入口。共享 Menu 中既有 LDLib2 组件按实际依赖与服务端加载结果判断，不能机械移入 client。
- 整理命名和导入时使用有意义的英文名与明确导入，清除迁移产生的无用导入，不以结构整理为由批量格式化无关文件。简洁指减少不必要的复杂度，不把多步逻辑压成一行。

## 迁移与验证

- 先检查调用方、包内可见性、反射类名、Mixin 配置、构建任务入口与文档引用。移动真实文件并同步引用，不保留重复副本。
- Windows 仅改大小写时经临时目录完成重命名；已有 Git 跟踪时核对索引也记录了新大小写。
- 文件迁移只调整必要的包声明、导入、全限定名和路径引用。职责拆分可迁移字段与方法并更新调用方，但保留方法逻辑、初始化顺序、可见性边界及事件连接；不保留重复实现。核对方法体与数据定义，尤其是 Codec、同步与死亡复制策略。
- 保持 UI Java 行为、LSS、贴图与玩法数据原样。若需改变行为，作为独立需求处理，不在结构迁移中夹带修复或设计调整。
- 检查所有 Java 文件的目录与包声明一致、旧路径引用消失。代码迁移执行 `build` 与 `compileGameTestJava`。拆分注册、持久化或公共服务端调用链后，按[构建验证技能](../srps-project-verification/SKILL.md#按改动选择检查)选择轻量检查与服务端 GameTest。遇到仅大小写搬迁后的旧文件快照，使用 clean 和 --no-daemon 重新验证。
- 不为结构整理新增依赖或升级版本；报告实际执行的检查，区分编译通过与游戏内验证。
