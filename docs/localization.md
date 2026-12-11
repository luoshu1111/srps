# 本地化规范

所有固定显示文字由 `src/main/resources/assets/srps/lang/` 管理。Java、数据定义、模板、样式及代码示例只能引用键；禁止把中文改成英文、Unicode 转义或分段拼接后继续硬编码。源码注释不承担自然语言说明，设计解释放在文档。

此规则涵盖标题、按钮、节点及命途名称、参数、选项、悬浮说明、配置说明、单位、命令回复和操作失败信息。纯数字、数学符号、图形按钮符号、资源路径、协议字段、注册 ID、正则和测试断言 ID 属于程序数据。玩家输入、实体名称及导入的自定义名称保持原文，不作为语言键保存或改写。

命令串也是程序数据：快捷键发送的 `srps ui` 必须保持命令语法，不能抽取到语言文件，也不能先翻译再执行。不得仅凭包含空格就把字符串判定为描述文案。`sendCommand`、命令注册、网络消息名、组件 ID 和存档字段禁止引用翻译结果。`PathCommands.OPEN_UI` 是界面入口共用命令，服务端回归检查必须验证它能解析并创建菜单。

## 语言资源与键

- `zh_cn.json` 保存简体中文，`en_us.json` 是 Minecraft 默认回退语言。两者在同次改动中同步新增、修改和删除，保持键集合、参数编号与表达含义一致；英文必须是完整译文，不使用中文回退，不遗留与中文效果不符的旧译文。翻译直接修改语言资源，不在 Java 中选择语言。
- 新键使用 `srps.<功能>.<语义>`，例如 `srps.unit.seconds`、`srps.command.path_status`。同义文案复用已有键；不同含义不能只因当前中文相同就强行共用。迁移留下的 `text_N` / `format_N` 键保持稳定，不按行号重排，不再新增同类编号键。
- 名称、描述及主题 `name` 字段保存键。`PathType.displayName()`、节点 `label()`、触发器名称、参数标签等静态字符串接口返回键；不能在注册或静态初始化时缓存翻译结果。
- 参数提供、需求、消费和覆盖的判断使用 `srps.parameter.*` 等稳定键。不得拿客户端译文参与 `equals`、`switch`、注册、序列化或游戏规则判断。
- 文档中的示例命名空间需要资源包提供对应语言条目。主题数据包的名称键由配套资源包翻译；已有玩家数据与注册 ID 不做本地化迁移。

## 中英同步与术语

- 文案或玩法含义变化时同步检查两种语言中的名称、摘要、说明、示例及错误提示。不能只保证键存在；数值、单位、限制和操作必须一致。英文按自然语序表达，不机械照搬中文标点和句式。
- 节点默认摘要只说效果；Shift 只补用法和一个简短示例，不追加机制百科或费用算法。完整写作规则见[节点介绍技能](../.agents/skills/srps-list-tooltips/SKILL.md#节点介绍与中英同步)。示例核对实际连线与归属，使用和界面一致的名称。
- 星穹铁道术语采用官方英文；已有明确对应可沿用，不确定时核对官方公告或 HoYoWiki。模组自定义机制不强行套用原作的不同概念。修改术语需同步全部出现位置。

| 中文 | 英文 | 范围 |
| --- | --- | --- |
| 命途 | Path | 星穹铁道术语 |
| 开拓 | Trailblaze | 命途名；开拓者才是 Trailblazer |
| 繁育 | Propagation | 命途名；普通生物繁殖用 breeding |
| 贪饕 | Voracity | 命途名 |
| 欢愉 | Elation | 命途名 |
| 存护 | Preservation | 命途名 |
| 虚无 | Nihility | 命途名 |
| 丰饶 | Abundance | 命途名 |
| 巡猎 | The Hunt | 命途名 |
| 毁灭 | Destruction | 命途名 |
| 智识 | Erudition | 命途名 |
| 行迹 | Trace / Traces | 单个节点 / 系统 |
| 魔阴身 | mara-struck | 状态；标题中用 Mara-struck |
| 侵蚀 | Erosion | 本模组数值机制，与魔阴身状态区分 |
| 虚数能 | Imaginary Energy | 本模组资源，不是原作开拓力 Trailblaze Power |
| 接口费用上限 / 费用成长 | Interface Capacity / Capacity Growth | 本模组可容纳节点的预算 |
| 节点占用费用 | Node Cost | 节点占用的预算 |
| 任何生物 / 生物 / 普通实体 | Entities / Mobs / Non-living Entities | 按本模组筛选范围区分，Entities 包括玩家与非活体实体 |

核对来源：[官方 2.1 公告](https://hsr.hoyoverse.com/en-us/news/123034)涵盖命途、行迹与贪饕用语；[官方 3.0 公告](https://hsr.hoyoverse.com/en-us/news/127987)涵盖 Traces、Abundance、Imaginary 等；[HoYoWiki 魔阴身士卒](https://wiki.hoyolab.com/pc/hsr/entry/107?crawler=bingbot)确认 Mara-Struck 用语。术语表中的模组机制译名为项目约定，不宣称为官方译名。

## 模板与数字

仅数字、数量、秒数或档位不同的文案必须共用模板。当前格数、点数、次数、秒数分别复用 `srps.unit.blocks`、`srps.unit.points`、`srps.unit.times`、`srps.unit.seconds`。

| 用途 | 写法 |
| --- | --- |
| 一个参数 | `%s` |
| 多个参数及可调整语序 | `%1$s`、`%2$s` |
| 显示一个百分号 | `%%` |
| 小数精度 | 先将数值格式化，再作为 `%s` 的参数 |

`%%` 不是数值占位符。不要为 1、2、3、4 等各造一个键；不要把句首、单位、句尾拆成若干翻译再拼接。完整句子应是一个模板，必要的嵌套状态也是可翻译组件。资源内不使用 `%d`、`%.2f` 等 Java 数字格式；数字格式只用于代码里的数值转换。

```java
Texts.component("srps.unit.seconds", seconds);
Texts.component("srps.command.path_status", path.displayName(), path.getSerializedName(), points, level);
```

## 组合描述

命途解锁条件、点数来源、里程碑和节点 Shift 详情使用可翻译组件。纯文本行用 `Texts.lines(...)`，带参数的行用 `Texts.component(...)`。同一动作同时出现在解锁条件和奖励里时，复用动作键，由外层模板表达点数和额外奖励。带例外条件、公式或多项奖励的说明可保留独立句子。

连线示例用 `NodeExamples.chain(...)` 按执行顺序传入界面名称键。节点和触发器可以共用同一个示例，带设置的步骤复用节点的名称与选项模板。译者可以调整例句和参数的位置，连线顺序始终按实际执行顺序显示。

## 组件与服务端边界

- 优先 `Texts.component(key, args)` 或 Minecraft 的 `Component.translatable`。`Texts` 使用原生可翻译组件，并附带资源中的默认回退；嵌套键参数保留为组件。资源包和当前客户端语言仍优先。
- LDLib2 的 `Label`、`Button` 接收组件；其字符串重载也支持键。只接受字符串的 `Dialog.setTitle`、搜索索引及现有字符串描述接口，在最终显示边界调用 `Texts.resolve` / `Texts.format`，不把结果当作身份。
- 服务端反馈使用 `Component[]`、`componentS2C` 或原生组件序列化。禁止服务端 `.getString()` 后塞入字符串消息；快照使用 Minecraft 原生组件 JSON。普通数值、ID 和玩家输入照常同步。
- 玩家名称、预设名称等原始数据使用 `Component.literal(value)`，不能传给 `Texts.component` 或 LDLib2 会自动翻译的字符串重载；本地化检查允许这些动态原文，禁止其中硬编码描述文案。
- 可预期的操作错误通过 `Texts.error(key, args)` 抛出，接收方用 `Texts.message(error)` 保留参数与翻译结构。不要直接把异常 `getMessage()` 显示给玩家，也不要将第三方内部异常细节作为界面提示。
- 配置文件注释和系统创建的预设名称只能在其必须保存字符串的边界解析；既有玩家自定义名称不翻译、不改写。测试反馈使用断言 ID，测试界面的固定文案同样用键。

虚卒沿用官方英文 Voidranger。摧残（Ravage）和奉还（Reprisal）为本模组机制。[HoYoWiki](https://wiki.hoyolab.com/pc/hsr/entry/1618?lang=en-us)

## 必须验证

`verifyLocalization` 已接入 `check`，进而接入 `build`。它检查源码中文及转义中文、正式源码中的描述性字符串、直接显示的文字字面量、键引用、重复键、语言键集合、占位符合法性及参数集合，并验证组件切换语言、嵌套参数、百分号、节点参数匹配和注册扩展。交付前还须检查英文无残留中文，并逐项核对改动文案的双语语义与术语；键集合一致不代表翻译完成。

```powershell
.\build-local.ps1 verifyLocalization verifyUiTheme compileGameTestJava --offline --console=plain
```

检查通过不等于游戏内视觉验收。纯文案迁移不自动启动游戏，也不操作系统鼠标、键盘或焦点。发现无关的既有检查失败，应保留检查并报告原因，不能降低断言或修改无关资源来消除失败。

命令入口或菜单同步改动另运行 `runGameTestServer -PgameTestNamespaces=srps_ui`。该专项在服务端执行实际命令，创建各命途的档案、技能树、能力编辑器并编码初始同步数据，覆盖组件 JSON/网络往返及预设原名保留；不代替客户端渲染与真实连接验收，不操作桌面输入。
