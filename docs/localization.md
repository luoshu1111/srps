# 本地化规范

所有固定显示文字由 `src/main/resources/assets/srps/lang/` 管理。Java、数据定义、模板、样式及代码示例只能引用键；禁止把中文改成英文、Unicode 转义或分段拼接后继续硬编码。源码注释不承担自然语言说明，设计解释放在文档。

此规则涵盖标题、按钮、节点及命途名称、参数、选项、悬浮说明、配置说明、单位、命令回复和操作失败信息。纯数字、数学符号、图形按钮符号、资源路径、协议字段、注册 ID、正则和测试断言 ID 属于程序数据。玩家输入、实体名称及导入的自定义名称保持原文，不作为语言键保存或改写。

## 语言资源与键

- `zh_cn.json` 保存当前中文文案，`en_us.json` 是 Minecraft 默认回退目录，两者保持键集合一致。已有英文译文继续保留，本次抽取的未译条目使用中文回退；不能把回退条目宣称为已完成的英文翻译。后续翻译直接修改目标语言资源，不修改 Java。
- 新键使用 `srps.<功能>.<语义>`，例如 `srps.unit.seconds`、`srps.command.path_status`。同义文案复用已有键；不同含义不能只因当前中文相同就强行共用。迁移留下的 `text_N` / `format_N` 键保持稳定，不按行号重排，不再新增同类编号键。
- 名称、描述及主题 `name` 字段保存键。`PathType.displayName()`、节点 `label()`、触发器名称、参数标签等静态字符串接口返回键；不能在注册或静态初始化时缓存翻译结果。
- 参数提供、需求、消费和覆盖的判断使用 `srps.parameter.*` 等稳定键。不得拿客户端译文参与 `equals`、`switch`、注册、序列化或游戏规则判断。
- 文档中的示例命名空间需要资源包提供对应语言条目。主题数据包的名称键由配套资源包翻译；已有玩家数据与注册 ID 不做本地化迁移。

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

## 组件与服务端边界

- 优先 `Texts.component(key, args)` 或 Minecraft 的 `Component.translatable`。`Texts` 使用原生可翻译组件，并附带资源中的默认回退；嵌套键参数保留为组件。资源包和当前客户端语言仍优先。
- LDLib2 的 `Label`、`Button` 接收组件；其字符串重载也支持键。只接受字符串的 `Dialog.setTitle`、搜索索引及现有字符串描述接口，在最终显示边界调用 `Texts.resolve` / `Texts.format`，不把结果当作身份。
- 服务端反馈使用 `Component[]`、`componentS2C` 或原生组件序列化。禁止服务端 `.getString()` 后塞入字符串消息；快照使用 Minecraft 原生组件 JSON。普通数值、ID 和玩家输入照常同步。
- 可预期的操作错误通过 `Texts.error(key, args)` 抛出，接收方用 `Texts.message(error)` 保留参数与翻译结构。不要直接把异常 `getMessage()` 显示给玩家，也不要将第三方内部异常细节作为界面提示。
- 配置文件注释和系统创建的预设名称只能在其必须保存字符串的边界解析；既有玩家自定义名称不翻译、不改写。测试反馈使用断言 ID，测试界面的固定文案同样用键。

## 必须验证

`verifyLocalization` 已接入 `check`，进而接入 `build`。它检查源码中文及转义中文、正式源码中的描述性字符串、直接显示的文字字面量、键引用、重复键、语言键集合、占位符合法性及参数集合，并验证组件切换语言、嵌套参数、百分号、节点参数匹配和注册扩展。

```powershell
.\build-local.ps1 verifyLocalization verifyUiTheme compileGameTestJava --offline --console=plain
```

检查通过不等于游戏内视觉验收。纯文案迁移不自动启动游戏，也不操作系统鼠标、键盘或焦点。发现无关的既有检查失败，应保留检查并报告原因，不能降低断言或修改无关资源来消除失败。
