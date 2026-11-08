---
name: srps-project-structure
description: 整理命途模拟 srps 的文件路径、Java 包与代码职责结构时使用；不用于修改玩法设计、UI 外观或交互。
---

# 项目路径与代码结构

参考 [PrimogemCraftNeo 项目规范](https://github.com/Primogem-Studio/PrimogemCraftNeo/blob/main/.agents/skills/primogemcraft-standard/SKILL.md) 的路径定位、职责划分、源码与产物隔离及迁移验证原则，按 srps 现状适配。上游专属玩法、UI、命名词典、var 风格和注册字段约定不引入本项目；本地 AGENTS.md 优先。

## 组织规则

- 从包含 build.gradle 与 src 的工作区根目录执行命令；文档链接相对所在文档解析，不写死盘符、用户名或缓存目录。
- 保留根包 net.luoshu.srps.neoforge；Java 包名使用小写，目录与 package 声明逐段一致。类名保持有意义的英文，不因路径整理改动注册 ID、语言键、网络 ID、存档键或资源位置。
- 先寻找现有职责模块，避免新增含义不明的 tool、util 或重复实现。只在存在独立职责时拆包，不为单个小类建立多层空架构。
- initial 按注册对象类别集中注册，保留主类统一入口；client 放客户端行为，client/hud 放 HUD，client/ui 放客户端视觉辅助。带服务端状态的 Menu 与共享 UI 继续位于 ui，不因名称含 UI 就搬到 client。
- path/<命途英文名> 放命途专属实现；path/general 根目录保留 PathType。共享状态放 data，成长、命途点数、升级与开启放 progression，玩法事件与奖励放 gameplay，命令放 command，词条定义及运行效果放 talent。
- 正式资源在 src/main/resources，元数据模板在 src/main/templates；数据生成产物在 src/generated/resources，由生成器维护。build、run、logs、.gradle 是产物或运行状态，不作为源码整理。
- src/test 保留轻量检查，src/gameTest 保留依赖游戏环境的检查，tools 放仓库开发工具；不将这些类混入主源码。
- docs 放维护文档，docs/for-human 放设计资料；搬迁时同步链接。项目本地 skill 放 .agents/skills/<skill-name>/SKILL.md。

## 迁移与验证

- 先检查调用方、包内可见性、反射类名、Mixin 配置、构建任务入口与文档引用。移动真实文件并同步引用，不保留重复副本。
- Windows 仅改大小写时经临时目录完成重命名；已有 Git 跟踪时核对索引也记录了新大小写。
- 保持逻辑、UI Java 实现、LSS、贴图和玩法数据原样；只改迁移必需的包声明、导入、全限定名和路径引用。若需改变行为，作为独立需求处理。
- 检查所有 Java 文件的目录与包声明一致、旧路径引用消失；执行 build 与 compileGameTestJava。遇到仅大小写搬迁后的旧文件快照，使用 clean 和 --no-daemon 重新验证。
- 不为结构整理新增依赖或升级版本；报告实际执行的检查，区分编译通过与游戏内验证。
