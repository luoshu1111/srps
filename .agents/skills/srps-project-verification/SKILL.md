---
name: srps-project-verification
description: 为 srps 的代码、资源或构建改动选择验证任务，定位本机 Java 与 Gradle，或排查构建运行环境时使用；技能及文档改动只做静态检查。
---

# 构建与迁移验证

本技能定义 srps 的工具定位和验证流程，使用本仓库的启动脚本与测试任务。所需项目约定均保存在本仓库，用户指令与本地 [AGENTS.md](../../../AGENTS.md) 优先。

## 定位工具

- 在工作区根目录读取 build.gradle、gradle.properties、gradle/wrapper/gradle-wrapper.properties，确认当前 Java 工具链、Gradle、NeoForge 与依赖版本。不要为适配本机升级依赖或改写构建配置。
- 检查可用 JDK 与 JAVA_HOME，不修改用户全局环境。优先使用完整仓库 Wrapper；只有 properties 而没有脚本和 Wrapper JAR 不算可运行入口。
- Windows 优先使用 build-local.ps1；它只为本次进程设置 socket 目录并恢复环境。其他平台使用可用的仓库 Wrapper，不复制 Windows 的路径或环境设置。
- Wrapper 缺失时，查找与配置版本匹配的已安装 Gradle，或当前 GRADLE_USER_HOME 下的对应缓存发行版；未设置该变量时从当前用户目录定位。不要使用任意缓存版本或写死其他机器的路径。
- 缺少工具或依赖时明确报告缺项，继续不依赖该条件的检查。缓存完整时可加 --offline；缺缓存时按网络可用情况正常解析依赖，不能把离线解析失败误判为源码错误。

## 按改动选择检查

| 改动 | 验证 |
| --- | --- |
| 仅技能或文档 | frontmatter、相对链接、约定冲突与 git diff --check；无需游戏构建 |
| Java、资源或构建配置 | build；项目 check 已包含 testPathProgress |
| 包路径、方法归属或测试引用迁移 | build 与 compileGameTestJava；核对目录/package、反射字符串、任务入口和旧引用 |
| 注册、持久化、公共服务端调用链或游戏逻辑 | 上述构建检查，并运行覆盖该改动的现有服务端 GameTest |
| 客户端交互或渲染 | 相关编译及客户端专项验证；服务端测试不能证明 UI 正常 |

Windows 当前入口：

```powershell
.\build-local.ps1 build compileGameTestJava --offline --console=plain
.\build-local.ps1 runGameTestServer --offline --console=plain
```

客户端工作先按 AGENTS.md 阅读 [LDLib2 UI 指南](../../../docs/ldlib2-ui-guide.md)，再选择现有专项入口。不要因迁移几个导入就启动无关客户端测试。数据生成仅在修改生成器或确需重生成时运行，产物不手工维护。

## 核对与报告

- 复用已有轻量检查和 GameTest，不引入测试依赖、不向正式源码添加自测入口。仅当现有检查无法覆盖实际风险时补充最小回归检查。
- 失败后先看错误再决定修复或重试。仅大小写重命名造成旧快照时可用 clean 和 --no-daemon；不要把清空缓存作为日常步骤。
- 检查通过后，仅在新的相关修改、失败或未解决疑点出现时重跑。区分静态核对、测试源码编译、测试执行和游戏内视觉验证，报告实际结果与未验证范围。
- 验证不隐含提交或推送授权。保留与当前任务无关的已有改动。
