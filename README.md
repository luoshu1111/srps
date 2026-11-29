# 命途模拟 srps

Minecraft 1.21.1 · NeoForge 21.1.259 · Java 21。

九种命途分别保存可消费命途点数与独立等级；每升一级消耗`2*当前等级+1`点。获得命途点数不自动升级，花费命途点数不降低等级。

K 打开 LDLib2 命途菜单。当前开放开拓和丰饶，20级可编辑能力，选为主命途后生效。编辑器支持连线、分叉、参数调整、框选移动、复制粘贴、撤销重做和预设。

当前开放开拓和丰饶，提供18种组合节点。支持命中、受伤、开拓专属移动和丰饶专属血量变动触发；血量变动当前锁定正向，提供实体与实际变动数值。下蹲、疾跑、跳跃共用画布判定与接口条件。执行 `/srps node_demo` 添加吸血、反击、蓄力分流三个预设并打开编辑页，再选择预设应用。命令不会自动提级或覆盖同名预设。

节点、来源配置、注册和执行使用当前数据结构；已删除旧词条、购买时长、专有技能空链和兼容层，不支持旧存档或旧分享码。现行分享码使用 SRPS2。详细玩法见[当前能力节点](docs/dynamic-path-abilities.md)。

## 构建与测试
源码分为 `src/main` 和可选的 `src/test`：正式逻辑、服务与资源全部在 main；轻量检查在 test/java，游戏检查在 test/gameTest。整个 `src/test` 可直接删除，正式构建、客户端与服务端不依赖它；删除后不再提供专项测试任务。普通开发运行不加载测试类。

构建入口为 `build.gradle`，`build-local.ps1` 仅包装 Windows 环境，`gradlew` / `gradlew.bat` 是同一 Gradle Wrapper 的平台入口。强制检查在 `gradle/verification.gradle` 和 `tools/verification/java`，始终执行本地化与 UI 主题检查；测试任务及专用运行配置集中在 `src/test/testing.gradle`。产物统一在 `build`，发布包在 `build/libs`，测试运行数据在 `build/runs`；正常游戏存档继续保留在 `run`。

```powershell
.\build-local.ps1 build compileGameTestJava --offline --console=plain
.\build-local.ps1 runGameTestServer --offline --console=plain
```

首次构建依赖未缓存时去掉`--offline`。脚本为本次Java进程设置Unix socket目录以启用TCP回退，结束后恢复环境变量。构建输出`build/libs/srps-neoforge-1.21.1-1.0.0.jar`。

客户端和服务端都需要安装 LDLib2 2.2.45、Photon 2.2.11 和 GeckoLib 4.8.4 的 Minecraft 1.21.1 NeoForge 版本。传送锚点的方块和物品共用 GeckoLib 模型与待机动画。

开发运行环境自动加载 Jade 15.10.5（目标信息与血量）和 Cloth Config 15.0.140。这些辅助模组不会打包进发布 JAR。Cloth Config 为客户端可选依赖，未安装时仍可运行；安装后可在“模组 → srps → 配置”通过尺寸滑块调整命途界面，保存后重新打开命途菜单生效。

命途菜单通过 LDLib2 原生动态尺寸与 Taffy 布局兼容原版“界面尺寸”，并可通过游戏目录的 `config/srps-client.toml` 中 `pathUiScale` 调整整体大小：默认 `1.0`，范围 `0.5～2.0`，重新打开菜单生效。布局以原版界面尺寸5的原先样子为基准，窗口不支持5时使用可用上限；改变原版界面尺寸只改变显示比例，不重新挤压内部排布。配置倍率在此基础上叠加，`0.7` 为默认尺寸的70%，`2.0` 按两倍显示，超出窗口时使用 LDLib2 原生 `ScrollerView` 的滚动条查看，画布自身的拖动及滚轮操作保持原样。

能力编辑器空白处按住左键静止约 `0.35` 秒后拖动可框选多个节点；按住 Ctrl 框选会将新框内节点与原有选择合并，普通框选替换选择。重叠节点不会重复计数，缩小选框会移除本次不再框住的节点；Ctrl 框空白保留原选择，普通单击空白清除选择。立即拖动空白仍平移画布，滚轮仍缩放。节点卡片的空白、图标、标题和说明都可拖动，选中后拖动任一卡片主体可整体移动；端口、删除、展开、滑块和其他操作控件保持原有交互。选中节点显示金色边框，点击“删除所选”批量删除节点及相连的线；“取消”或右键可清除选择。检测接口可拖动，不参与框选。

能力编辑快捷键：Ctrl+A 全选已放置节点；Ctrl+C 复制选中节点、参数和内部连线到系统剪贴板；Ctrl+V 在鼠标附近粘贴并选中新节点，连续粘贴错位放置；Del 删除选中节点及相连的线。搜索和参数输入框获得焦点时仍执行文字操作。粘贴不复制检测接口及外部连线，已存在的同种技能节点会跳过并提示；服务端整批校验解锁条件、节点数量和图结构，失败不保存部分内容。

框选结果直接支持 Ctrl+C/Ctrl+V；尚未松开框选或正在拖动单个、整组节点时也可复制，保留当前相对位置。拖动中粘贴会先结束当前拖动，再在鼠标附近放置副本。

Ctrl+Z 撤销节点编辑，Ctrl+Y 重做。当前编辑会话保留最近64次变更，支持移动、增删、粘贴、连线、参数、触发条件与应用预设；一次批量操作算一步，新增编辑会清空重做分支。输入框继续使用文字撤销与重做。恢复时服务端重新校验，接口成长购买和资源消耗不回退，关闭后重新打开编辑器会开始新的历史记录。

节点列表、连接参数、接口与节点设置及预设窗口也可从面板空白或说明区域拖动；按钮、滑块、输入框和滚动条保持原有操作，不触发拖窗。

## Java调用

```java
PathEXPManager.increase(player, SrpsPaths.TRAILBLAZE, 0.05);
PathEXPManager.decrease(player, SrpsPaths.TRAILBLAZE, 10);
PathData.setLevel(player, SrpsPaths.TRAILBLAZE, 10);
PathLeveling.upgrade(player, SrpsPaths.TRAILBLAZE);
MainPathManager.select(player, SrpsPaths.TRAILBLAZE);
PathData.setMaxImaginaryEnergy(player, 750);
```

所有更改在服务端游戏线程执行。`setLevel`只改等级；增减命途点数只改余额；`upgrade`同时检查余额、扣费并提升一级。服务端持久化与同步使用NeoForge Attachment。

批量注册集中到`registry`，其中`SrpsPathData`负责命途 Attachment，`PathData`负责数据访问与服务端修改；运动同步协议位于`network/PathMovementSync`，由主类显式注册。UI位于`ui`，技能树读取命途定义，外观样式在`assets/srps/lss`；HUD位于`client/hud`。正式资源只维护`src/main/resources`，build为生成输出。

`system/path/general` 根目录保存命途定义与注册契约；其余按 data、progression、gameplay、command 和 ability 分责。PathAbilitySourceConfig 保存来源规则，PathAbilityDesign 保存图，PathAbilityCircuits 校验编辑，PathAbilityExecution 执行事件，SrpsAbilityNodes 装配类型目录。具体职责见[代码结构](docs/code-structure.md)，新增内容见[注册框架](docs/registration-framework.md)。

配置文件定义集中在 `config` 包，由主类显式注册。`PathUiConfig` 保存客户端缩放偏好，`PathAbilityConfig` 保存服务端能力设置；配置界面位于 `client/ui/PathConfigScreen`。

等级封顶100级，等级收益仅在对应主命途生效。`setMaxImaginaryEnergy` 设置基础容量，实际总容量另加主命途成长，详见[等级成长](docs/path-growth.md)。

完整规则、测试范围、设计缺口和资源位置见[当前实现清单](docs/implementation-status.md)。动态触发器、修饰器及分支连线见[动态命途技能](docs/dynamic-path-abilities.md)。LDLib2接入笔记见[UI协作指南](docs/ldlib2-ui-guide.md)。

玩家可以用资源包 JSON 和 PNG 添加界面主题和图文页。主题填写名称键和 `"palette": "pink"` 即可生成整套配色，也可以单独换色或换图。内置资源包「玫瑰星轨」随模组自动加载，可在命途界面右上角的「外观」中选择。[资源包制作指南](docs/ui-themes.md)

Windows 下的 IDE runClient 现自动使用项目 .gradle/sockets 目录，修复创建世界时的本地 socket 错误。UI 自动验证：`.\build-local.ps1 runClient -PverifyPathUi --offline`（独立测试存档）。


除虚无外，命途点数余额达到625可保底开启，不消耗点数。毁灭专属行为门槛改为本命途点数余额25，欢愉点数余额225自动开启。已开启标记永久保留；登录时按当前条件检查。详情页逐项展示条件，完整清单见[九命途开启条件](docs/unlock-conditions.md)。
