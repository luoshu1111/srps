# 命途模拟 srps

Minecraft 1.21.1 · NeoForge 21.1.259 · Java 21。

九种命途分别保存可消费命途点数与独立等级；每升一级消耗`2*当前等级+1`点。获得命途点数不自动升级，花费命途点数不降低等级。

K打开LDLib2命途菜单，管理升级、主命途和转化；技能树支持拖动、滚轮缩放和100级主干，右键逐级返回。首次选主命途不受罚，改选或背离获得60秒风化诅咒。详情页新增“06 命途能力编辑”，转化顺延为“07 融入虚无”。能力编辑使用独立连线画布，支持平移、缩放、拖动组件、展开词条档位及连接接口；右键先取消连线或收起档位，再返回详情。

开拓、存护、巡猎、丰饶、毁灭、繁育、贪饕已接入10级前置、20级检测专长、30级八种通用词条及40级共19种专有词条。20/40/60/80/100级各开一个检测接口，专长、通用、专有共用五槽；水下加速与疾跑加速需分别装配。购买消耗命途点数，运行消耗虚数能；已买档位可免费装卸切换，服务端校验生效条件。专有词条各档价格、能耗、遗传与卵存档边界见[当前实现清单](docs/implementation-status.md)。虚无、欢愉及80级分水岭继续暂缓。

技能树可购买20～100级时长分支，每10级＋5秒，价格10～90点，全部购买后55秒。词条支持跨档累计购买，在目标节点进行按住左键1.5秒服务端读条后一次扣款解锁所有未购低档；旧版天赋及召唤快捷键已移除。

## 构建与测试

技能树词条在原画布展开档位，通用库直接显示八种具体词条；点击档位或合并后的时长节点即可购买。节点使用分段圆环与短弧，文字与连线分离；长分支可上下拖动查看，右键先收起档位、再收起词条库。

疾跑加速仅在玩家正在疾跑且检测条件满足时生效，停止疾跑后撤销速度加成。开拓的特长上限为×5，通用上限为×2；存护防御特长为×3，通用为×1.5。其他词条的检测持续时间不受此速度撤销影响。

```powershell
.\build-local.ps1 build --offline --console=plain
.\build-local.ps1 runGameTestServer --offline --console=plain
```

首次构建依赖未缓存时去掉`--offline`。脚本为本次Java进程设置Unix socket目录以启用TCP回退，结束后恢复环境变量。构建输出`build/libs/srps-neoforge-1.21.1-1.0.0.jar`。

运行需要独立安装GeckoLib4.8.4和LDLib2 2.2.41。LDLib2依赖已通过官方Maven声明，兼容范围上界暂定2.3；升级依赖后应重新验证。

开发运行环境自动加载 Jade 15.10.5（目标信息与血量）和 Cloth Config 15.0.140。这些辅助模组不会打包进发布 JAR。Cloth Config 为客户端可选依赖，未安装时仍可运行；安装后可在“模组 → srps → 配置”通过尺寸滑块调整命途界面，保存后重新打开命途菜单生效。

命途菜单通过 LDLib2 原生动态尺寸与 Taffy 布局兼容原版“界面尺寸”，并可通过游戏目录的 `config/srps-client.toml` 中 `pathUiScale` 调整整体大小：默认 `1.0`，范围 `0.5～2.0`，重新打开菜单生效。布局以原版界面尺寸5的原先样子为基准，窗口不支持5时使用可用上限；改变原版界面尺寸只改变显示比例，不重新挤压内部排布。配置倍率在此基础上叠加，`0.7` 为默认尺寸的70%，`2.0` 按两倍显示，超出窗口时使用 LDLib2 原生 `ScrollerView` 的滚动条查看，画布自身的拖动及滚轮操作保持原样。

能力编辑器空白处按住左键静止约 `0.35` 秒后拖动可框选多个节点；按住 Ctrl 框选会将新框内节点与原有选择合并，普通框选替换选择。重叠节点不会重复计数，缩小选框会移除本次不再框住的节点；Ctrl 框空白保留原选择，普通单击空白清除选择。立即拖动空白仍平移画布，滚轮仍缩放。节点卡片的空白、图标、标题和说明都可拖动，选中后拖动任一卡片主体可整体移动；端口、删除、展开、滑块和其他操作控件保持原有交互。选中节点显示金色边框，点击“删除所选”批量删除节点及相连的线，保留已解锁档位；“取消”或右键可清除选择。检测接口可拖动，不参与框选。

能力编辑快捷键：Ctrl+A 全选已放置节点；Ctrl+C 复制选中节点、参数和内部连线到系统剪贴板；Ctrl+V 在鼠标附近粘贴并选中新节点，连续粘贴错位放置；Del 删除选中节点及相连的线。搜索和参数输入框获得焦点时仍执行文字操作。粘贴不复制检测接口及外部连线，已存在的同种技能节点会跳过并提示；服务端整批校验解锁条件、节点数量和图结构，失败不保存部分内容。

框选结果直接支持 Ctrl+C/Ctrl+V；尚未松开框选或正在拖动单个、整组节点时也可复制，保留当前相对位置。拖动中粘贴会先结束当前拖动，再在鼠标附近放置副本。

Ctrl+Z 撤销节点编辑，Ctrl+Y 重做。当前编辑会话保留最近64次变更，支持移动、增删、粘贴、连线、参数、触发条件与应用预设；一次批量操作算一步，新增编辑会清空重做分支。输入框继续使用文字撤销与重做。恢复时服务端重新校验，购买解锁及资源消耗不回退，关闭后重新打开编辑器会开始新的历史记录。

节点列表、连接参数、接口/技能设置及预设窗口也可从面板空白或说明区域拖动；按钮、滑块、输入框和滚动条保持原有操作，不触发拖窗。

## Java调用

```java
PathEXPManager.increase(player, PathType.HUNT, 0.05);
PathEXPManager.decrease(player, PathType.HUNT, 10);
PathData.setLevel(player, PathType.HUNT, 10);
PathLeveling.upgrade(player, PathType.HUNT);
MainPathManager.select(player, PathType.HUNT);
PathData.setMaxImaginaryEnergy(player, 750);
```

所有更改在服务端游戏线程执行。`setLevel`只改等级；增减命途点数只改余额；`upgrade`同时检查余额、扣费并提升一级。服务端持久化与同步使用NeoForge Attachment。

批量注册集中到`initial`，其中`SrpsPathData`负责命途 Attachment，`PathData`只负责数据访问与服务端修改；网络协议位于`network`，由主类显式注册。UI位于`ui`与各命途的独立技能树入口，外观样式在`assets/srps/lss`；HUD位于`client/hud`。正式资源只维护`src/main/resources`，build为生成输出。

`path/general`根目录保留`PathType`；其余分为`data`（存档与状态）、`progression`（成长、升级、开启与主命途）、`gameplay`（玩法事件与奖励）、`command`（命令）、`talent`（词条定义、配置与运行效果）。调用这些类时使用对应子包导入。

词条静态规则集中于`PathTalentRules`；`PathTalentLoadout`与`PathTalentDurations`负责存档及编码，时长升级由`PathTalentDurationUpgrades`校验和执行。查询规则无需依赖检测事件处理类。

Java 包目录统一小写；`PathEXPManager`、等级属性、虚数能恢复与背离惩罚归入`path/general/progression`，`PathCombat`归入`path/general/gameplay`。轻量数据检查位于`src/test`的`path/general/data`包。具体职责与迁移位置见[代码结构](docs/code-structure.md)，遵循[项目结构 skill](.agents/skills/srps-project-structure/SKILL.md)。

等级正式封顶100级；90个属性节点与新版天赋规则见[等级成长方案](docs/path-growth.md)，插槽、时长节点与解锁价格建议见[新版天赋制作方案](docs/for-human/talent-system-plan.md)。等级收益仅在对应主命途生效。`setMaxImaginaryEnergy`设置不含技能树的容量，实际总容量另加主命途成长。

完整规则、测试范围、设计缺口和资源位置见[当前实现清单](docs/implementation-status.md)。动态触发器、修饰器及分支连线见[动态命途技能](docs/dynamic-path-abilities.md)。LDLib2接入笔记见[UI协作指南](docs/ldlib2-ui-guide.md)。旧版方案已删除。

Windows 下的 IDE runClient 现自动使用项目 .gradle/sockets 目录，修复创建世界时的本地 socket 错误。UI 自动验证：`.\build-local.ps1 runClient -PverifyPathUi --offline`（独立测试存档）。


除虚无外，命途点数余额达到625可保底开启，不消耗点数。毁灭专属行为门槛改为本命途点数余额25，欢愉点数余额225自动开启。已开启标记永久保留；旧存档登录补判。详情页逐项展示条件，完整清单见[九命途开启条件](docs/unlock-conditions.md)。
