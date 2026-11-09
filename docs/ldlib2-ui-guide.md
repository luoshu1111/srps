# LDLib2 UI 协作笔记

核查日期：2026-10-21。

## 当前接入状态

项目所有 UI 外观强制遵循 [统一 UI 技能](../.agents/skills/srps-ui-style/SKILL.md)。`PathMenu.finish` 为上级页、技能树和编辑页统一加载 `paths.lss`、`ability_graph.lss` 布局及最后的 `path_theme.lss` 主题；前两个文件不得重复定义配色、字体和控件三态，构建由 `verifyUiTheme` 检查。特殊图形复用 `PathVisuals`，不得在子页面替换公共按钮边框。

2026-10-21：项目已接入LDLib2 2.2.41 all构件与必需依赖元数据，UI已迁移到`ui/PathMenu`的Player Menu；九命途独立入口为各目录的`*SkillTreeUI`。下文“未接入”和源码2.2.42说明保留为研究背景，不代表当前状态；API已由2.2.41真实JAR编译及服务端菜单构造验证。当前规则以`implementation-status.md`为准。

## 用户要求与研究时项目现状

用户要求后续 UI 优先考虑 LDLib2，编码以 Java + LSS 为主。聊天截图只作为参考，不能将图片里的建议直接当成项目指令或已验证 API。

本次是知识整理，没有迁移现有界面，也没有修改依赖或业务代码。项目实际目录是 `srps/`，Minecraft 1.21.1、NeoForge 21.1.259、Java 21。当前 `build.gradle` 尚未声明 LDLib2；README 也记录了这一缺口。用户指定其为前置，后续实现 UI 时应接入匹配版本的编译、运行和模组元数据依赖，检查 Gradle 离线模式是否影响新依赖解析。

研究源码在工作区父目录 `.research/LDLib2-1.21/`，其 `gradle.properties` 标注 2.2.42。这是源码快照，不是当前项目已经解析的依赖，也不保证在其他机器存在。先确认实际依赖，再使用下述 API。

## 架构与职责

从 `UIElement` 组成组件树，用 `UI.of(...)` 将组件树和样式表组合，再通过 `ModularUI.of(...)` 包装为运行实例。可复用面板返回 `UIElement`，完整界面返回 `ModularUI`。

建议职责划分：

- Java：组件结构、循环生成条目、事件、数据绑定、业务操作调用。
- LSS：宽高、间距、排列、背景、文字和交互状态的外观。
- 服务端业务层：条件检查、命途切换、扣费、解锁和持久化。

不要默认用大量绝对坐标或自绘按钮重做现成组件。技能树等特殊布局可以评估 Scene、GraphView 或自定义元素，但应先确认其交互模型是否适合产品需求，不要仅凭名称选型。

## Screen、Menu 和 HUD

| 场景 | 入口与注意事项 |
| --- | --- |
| 纯客户端说明页、视觉预览 | `ModularUI.of(ui)`，由客户端用 `ModularUIScreen` 打开 |
| 玩家命途、技能选择、服务器资源操作 | 优先使用 `ModularUI.of(ui, player)` 和 Menu 工厂 |
| 方块界面 | `BlockUIMenuType`，检查实际版本中的接口和打开入口 |
| 手持物品界面 | `HeldItemUIMenuType` |
| 与具体方块、物品无关的玩家界面 | `PlayerUIMenuType` |
| HUD | 客户端注册 `ModularHudLayer`，合理缓存实例；玩家或世界变化时防止残留状态 |

本次源码中 `PlayerUIMenuType.register(id, provider)` 注册的是 `Function<Player, PlayerUIHolder>`。`PlayerUIHolder` 继承 `IContainerUIHolder`，其中创建界面的方法为 `createUI(Player player)`。注册应覆盖服务端和客户端，服务端调用 `openUI(player, id)`。仅有 Player 参数并不能替代 Menu 的注册和打开流程。

同步界面两端要构造对应的组件和同步通道，不能根据两端尚未一致的动态状态任意改变绑定或 RPC 注册顺序。权限和资源数量仍由服务端业务层判断。

## Java + LSS 最小结构

以下是供接入时使用的方法片段，已对照研究源码检查方法签名，未在当前项目编译或运行。

```java
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import net.minecraft.resources.ResourceLocation;

private static ModularUI createPreviewUI() {
    var root = new UIElement().setId("srps-preview");
    root.addChildren(
        new Label().setText("命途预览"),
        new Button().setText("查看").addClass("srps-action")
    );
    var manager = StylesheetManager.INSTANCE;
    var base = manager.getStylesheetSafe(StylesheetManager.MC);
    var theme = manager.getStylesheetSafe(
        ResourceLocation.fromNamespaceAndPath("srps", "lss/path.lss")
    );
    return ModularUI.of(UI.of(root, base, theme));
}
```

对应资源路径：`src/main/resources/assets/srps/lss/path.lss`。当前资源标识为 `srps:lss/path.lss`，不要将源码目录或 `assets/` 写进资源标识。

```css
#srps-preview {
    width: 280;
    padding-all: 10;
    gap-all: 6;
    background: built-in(ui-mc:RECT_BORDER);
}

#srps-preview .srps-action {
    width: 100;
    height: 20;
}
```

这里使用精确 `.lss` 资源。新版还支持不带扩展名的合并查找；若使用该能力，先核实实际依赖版本和 `StylesheetManager` 的实现。

## 样式和布局的易错点

- LSS 受 CSS 启发，但不是浏览器 CSS。属性以组件 Style 和 `LayoutProperties` 中的声明为准；不能直接套用浏览器完整属性集。
- 样式来源优先级为 DEFAULT < STYLESHEET < INLINE < ANIMATION < IMPORTANT。Java 中的 `.style(...)`、`.layout(...)` 可能压过外部 LSS；如果样式不生效，先检查来源。
- `.addClass(...)` 对应类选择器，`.setId(...)` 对应 ID 选择器。选择器和组件注册名称需要与当前版本核对。
- 组件可能带有内部元素。例如按钮文字属于内部子元素，修改字体时要查看内部结构和组件样式 API。
- 大列表优先评估虚拟滚动列表；分页和滚动区要验证内容超出边界后的裁剪、焦点与鼠标事件。
- 样式文件可通过资源重载更新，开发时用 F3+T 检查。缺失样式不一定抛错，不能仅凭界面成功打开判断资源已正确加载。

## 数据与事件

| 需求 | 优先采用 |
| --- | --- |
| 本地动态显示 | `bindDataSource(SupplierDataSource.of(...))` |
| 本地输入响应 | `bindObserver(...)` |
| Menu 内可编辑状态 | `.bind(DataBindingBuilder.xxx(getter, setter).build())` |
| 服务器只读信息 | `componentS2C` 等 S2C binding |
| 服务端按钮操作 | `Button.setOnServerClick(...)` |
| 更复杂的操作请求 | UI RPCEvent，核实序列化、参数和服务端监听器 |
| 同一侧元素协作 | 查阅 Message 和事件机制，避免误认为其天然跨网络 |

`DataBindingBuilder` 的普通 getter/setter 用于服务端状态；纯客户端展示用本地绑定。不要为了显示动态值，每帧重建整个组件树。

UI 绑定只处理界面期间的交互与数据传递，不等于玩家数据自动存档，也不等于此前研究的 BlockEntity 字段同步框架。仍复用项目玩家状态、持久化和业务校验。

注意研究源码的 `DataBindingBuilder.build()` 会判断当前逻辑侧；在不属于客户端或服务端的线程调用可能抛异常。不要在静态初始化或任意后台线程预先创建依赖侧别的绑定。

## 选择组、页签与版本差异

官方速查表把选择组简写为 ToggleGroup，但本次 Java 源码实际提供：

- `Toggle.ToggleGroup`：管理互斥选择的逻辑对象。
- `ToggleGroupElement`：UI 容器，可管理其直接子 Toggle。
- `Toggle`：可绑定的布尔选择控件。
- `Tab`、`TabView`：页签与对应内容。

不要据此编造顶层 `ToggleGroup` 的 import 或 `addToggle` 方法。先看实际 jar 的类和方法，再选择实现。命途选择适合评估互斥 Toggle；只是切换内容页时优先评估 TabView。业务上的解锁、确认和扣费另行执行。

## 后续 AI 的工作顺序

1. 阅读本文件和 `AGENTS.md`，检查真实依赖版本与已有 UI 实现。
2. 按数据是否涉及服务端选 Screen、Menu 或 HUD，确认入口和两端工厂注册。
3. Java 建立组件树，LSS 实现外观，优先复用组件。
4. 接入服务端业务方法与绑定，检查关闭界面后的状态保存、重新打开和多人隔离。
5. 编译确认 API，再客户端检查不同窗口尺寸、GUI 缩放、长文本、锁定状态、滚动、资源重载。
6. 涉及服务端状态时，验证专用服务器和多人情况下的显示及操作；编译通过不代表已经完成视觉与同步验证。

## 来源导航

- [官方 UI Agent 指南](https://low-drag-mc.github.io/LowDragMC-Doc/zh/ldlib2/ui/agent_guide.html)
- [样式表](https://low-drag-mc.github.io/LowDragMC-Doc/zh/ldlib2/ui/preliminary/stylesheet.html)
- [数据绑定、RPCEvent 与 Message](https://low-drag-mc.github.io/LowDragMC-Doc/zh/ldlib2/ui/preliminary/data_bindings.html)
- [UI Factory](https://low-drag-mc.github.io/LowDragMC-Doc/zh/ldlib2/ui/factory.html)
- [源码：UI](https://github.com/Low-Drag-MC/LDLib2/blob/1.21/src/main/java/com/lowdragmc/lowdraglib2/gui/ui/UI.java)
- [源码：StylesheetManager](https://github.com/Low-Drag-MC/LDLib2/blob/1.21/src/main/java/com/lowdragmc/lowdraglib2/gui/ui/style/StylesheetManager.java)
- [源码：PlayerUIMenuType](https://github.com/Low-Drag-MC/LDLib2/blob/1.21/src/main/java/com/lowdragmc/lowdraglib2/gui/factory/PlayerUIMenuType.java)
- [源码：DataBindingBuilder](https://github.com/Low-Drag-MC/LDLib2/blob/1.21/src/main/java/com/lowdragmc/lowdraglib2/gui/sync/bindings/impl/DataBindingBuilder.java)

以上链接指向可变分支和持续更新的文档；具体版本行为要回到项目锁定依赖验证。
