# 命途界面主题

命途星图、档案、技能树、能力编辑器共用 `PathUiSupport.finish`。右上角“外观”打开 LDLib2 主题面板，切换以点击位置为圆心，在 0.6 秒内圆形扩散至 UI 画布边缘，圆外保留旧主题、圆内显示新主题；减少动效时直接切换。不关闭 Menu、不重建组件树，也不清空编辑草稿、缩放或服务端绑定。

内置主题：`srps:astral` 星穹、`srps:vanilla` 原版。星穹保持原外观；原版使用浅灰外壳、石墨灰画布与低饱和中性灰交互色，星图单独使用更深的炭灰背景。面板、按钮、输入槽全部由 LDLib2 原生 `rect`、`border`、`group` 组合，无外部参考图集或复制贴图。参考图片仅用于研究层次与结构，不随项目或构建产物分发。星系、等级/节点图标、专属柔光及状态反馈保留；机械师主题已移除。

客户端 `srps-client.toml` 仅保存所选 `theme`；背景与动效交给主题注册者定义，局内外观面板只有主题选择与完成按钮。旧的 `solidBackground`、`reducedMotion` 客户端配置不再参与外观。主题字段 `solid_background` 默认为 `false`，`animated` 默认为 `true`，旧数据包保持半透明、动态。静态主题同时停用装饰扫描、图标旋转、星系公转和页面转场，保留悬停/选中反馈及背离长按计时。既有 `galaxyRotation` 偏好独立保留；主题恢复动态后仍尊重该偏好。原有 `srps.ui.reducedMotion` 系统属性仍可用于强制减少动效。

## 数据包与资源包

注册表为 `srps:ui_theme`，由 NeoForge `DataPackRegistryEvent.NewRegistry` 注册并使用同一 Codec 原生同步到客户端。主题定义不依赖客户端类，不含节点规则或可执行脚本。

新增主题 `example:steel`：

```text
pack.mcmeta
data/example/srps/ui_theme/steel.json
assets/example/lss/themes/steel.lss
assets/example/textures/gui/steel_panel.png
```

`steel.json`：

```json
{
  "name": "example.theme.steel",
  "stylesheet": "example:lss/themes/steel.lss",
  "renderer": "srps:plain",
  "solid_background": true,
  "animated": false
}
```

`renderer` 可省略，默认 `srps:plain`；它关闭星穹的普通框线，仍保留图标、连线、选中反馈与命途专属柔光。`srps:astral` 保留原有框线。

`steel.lss` 使用 LDLib2 原生 LSS，不定义另一种解析语言。以 `.path-themed` 为选择器前缀，使主题覆盖公共外观，并覆盖挂在 UI 根节点上的下拉框、描述框与 Dialog。以下示例假设贴图为 16×16，边缘各 3 像素，使用 LDLib2 九宫格：

```css
.path-themed #paths-shell,
.path-themed #skill-tree-shell,
.path-themed #ability-shell {
    background: sprite(example:textures/gui/steel_panel.png, 0, 0, 16, 16, 3, 3, 3, 3) color(#f5ffffff);
}
.path-themed #paths-shell.path-solid,
.path-themed #skill-tree-shell.path-solid,
.path-themed #ability-shell.path-solid {
    background: sprite(example:textures/gui/steel_panel.png, 0, 0, 16, 16, 3, 3, 3, 3);
}
```

普通卡片、小框、按钮、文字、输入、滚动条及浮窗的选择器以 `assets/srps/lss/path_theme.lss` 为基准；`lss/themes/vanilla.lss` 是完整皮肤示例。只提供上面的壳背景规则时，其他角色沿用公共主题。必须保留图标按钮的 `empty` 三态规则，避免普通按钮底色覆盖星图和节点图标；必须为深浅内框分别保证文字对比度。主题的 `solid_background: true` 会给壳节点添加 `path-solid`，主题作者需给该分支提供不透明贴图或底色；`false` 使用普通分支，实际透明度由纹理或 LSS 的 alpha 决定。`animated: false` 启用静态绘制。两项都随主题切换，不由局内按钮覆盖。

数据包放世界 `datapacks`；客户端 `assets` 放资源包，服务端也可分发对应服务器资源包。单个包可同时包含 `data` 和 `assets`，但仍需分别启用它的两种用途。1.21.1 数据包版本为 48，资源包版本为 34：分别发布时使用各自的 `pack_format`。数据定义跟随世界动态注册表在进入世界时加载；修改后重新进入世界/重启服务器，不能把普通 `/reload` 当作动态注册表重建。贴图和 LSS 支持资源重载，复用 LDLib2 的样式热更新。

只替换内置皮肤不必新增数据包：在资源包覆盖 `assets/srps/lss/themes/vanilla.lss`，也可将其中背景改为自有 `sprite(...)`。数据包不传输 PNG 或 LSS。缺少样式或 Java 渲染器时暂用星穹，并在“外观”中提示；保留原选择，资源补齐后恢复。

## 色板与图案反色

数据定义可选 `colors` 和 `inverted_patterns`；未配置时保持原皮肤行为。颜色为六位 RGB，可带 `#`，不改变图形原有透明度。色板转换成 LDLib2 LSS；纹理替换仍使用原生 LSS。

```json
"colors": {
  "port": "777777",
  "port_hover": "B8B8B8",
  "port_selected": "D5D5D5",
  "slider_track": "777777",
  "slider_fill": "A3A3A3",
  "slider_handle": "4F4F4F",
  "path_logo": "303030"
},
"inverted_patterns": ["path_logo", "emblem", "action_icon", "watermark"]
```

| 用途 | 可配置键 |
| --- | --- |
| 连接点 | `port`、`port_hover`、`port_pressed`、`port_selected`、`port_disconnect` |
| 普通连线 | `wire_normal`，统一技能树主干、分支与能力节点图的普通连线及连线预览，保留预算与连接状态色 |
| 能力图连线 | `graph_wire` 可覆盖能力图的普通线色，`graph_wire_selected` 可突出当前连线源。预算告警和待断开状态优先 |
| 虚数能轮盘 | `wheel_surface`、`wheel_hover` 控制扇区底色与悬停色。外沿沿用 `port`、`port_selected`，文字沿用 `wire_normal`。轨迹使用预设的光束色 |
| 快捷键文字 | `key_hint` 为通用颜色，`tooltip_key_hint` 可单独适配悬浮框的阅读底色 |
| 滑块 | `slider_track`、`slider_fill`、`slider_handle`、`slider_hover`、`slider_pressed`、`slider_tick` |
| 展开箭头 | `expand_normal`、`expand_hover`、`expand_selected`、`expand_disabled` |
| 单色图案 | `path_logo` 档案/相性命途标志、`watermark` 专属节点水印、`tooltip_watermark` 悬浮框水印（默认沿用 `watermark`）、`emblem` 普通徽记、`action_icon` 操作线条、`galaxy_logo` 星图标志、`galaxy_emblem` 星图徽记 |

图案先按 `inverted_patterns` 反色，再应用同名显式颜色；星图使用独立键，浅色档案的反色不会影响星图。像素节点图标、等级图形与命途专属柔光保留原色。Java 主题可使用 `PathUiTheme` 的七参数构造器依次传入名称、样式、渲染器、色板、反色列表、`solidBackground`、`animated`。原有三参数和五参数构造器仍兼容，背景与动效默认分别为 `false`、`true`。

连接点和删除控件放在卡片内侧，收起与展开共用位置规则；展开用上下箭头区分状态。画布操作提示透明悬浮在画布底部，不占布局高度、不参与命中，显隐不改变编辑区域尺寸。Selector 的内联默认底图和箭头已清除，由公共主题与当前皮肤控制。

## Java 扩展

在客户端初始化的主线程任务中注册；公共注册、服务端代码不能加载 `PathUiSkin`。可以只注册渲染器并由数据包引用，也可以同时注册纯 Java 主题：

```java
PathUiSkin.registerRenderer(ResourceLocation.parse("example:instrument"), new PathUiSkin.Renderer() {
    @Override
    public IGuiTexture texture(PathUiSkin.Surface surface, UIElement element, IGuiTexture original) {
        return surface == PathUiSkin.Surface.PAGE_FRAME
            ? SpriteTexture.of("example:textures/gui/instrument_frame.png").setBorder(4)
            : original;
    }

    @Override
    public void mount(UIElement decoration) {
        decoration.addChild(new UIElement().addClass("instrument-background"));
    }
});
PathUiSkin.registerTheme(ResourceLocation.parse("example:instrument"), new PathUiTheme(
    "example.theme.instrument", ResourceLocation.parse("example:lss/themes/instrument.lss"),
    ResourceLocation.parse("example:instrument"), Map.of(), List.of(), true, false));
```

`Surface` 区分整页框、小框和普通按钮框。`texture` 返回 LDLib2 `IGuiTexture`，可组合 `SpriteTexture`、原版 GUI 精灵、动画或着色器；动画实现需尊重 `PathUiSkin.reducedMotion()`。`mount` 接收随页面生命周期管理的装饰容器，切换主题会清除旧子组件，可用 LDLib2 组件与绑定构建复杂背景；不得改变现有游戏控件、服务端绑定、草稿或命途专属图形。主题挂载时不要分配需要独立销毁的全局资源。相同 Java ID 重复注册会报错；同 ID 数据包定义覆盖 Java 主题。

## 验证

`build/check` 继续执行 `verifyUiTheme`：页面 LSS 不得定义外观，`lss/themes/*.lss` 只允许外观属性，不得改变布局。`PathThemeChecks` 验证两个内置定义的 Codec、资源路径、缺省渲染器、非法 ID/RGB、反色隔离、透明度保留、背景/动效注册字段及旧定义默认值。

新版原版皮肤检查源码 `ThemeUISmokeTest`：

专项启动脚本已清理，测试源码保留；运行前需配置对应测试开关和独立游戏目录。

该专项应使用独立开发存档，截图位于游戏目录的 `screenshots/theme-*.png`。它通过游戏组件 API 操作，不移动系统鼠标、模拟系统按键或切换窗口焦点。覆盖新版原版皮肤的星图、外观面板和下拉列表、注册定义的实心/静态、档案、技能树、参数、临时 Java 配色主题的实时换肤与节点选择；断言换肤前后 Menu 和未确认滑块实例不变，随后确认参数仍能服务端保存。它不替代完整玩法回归，也不测试原皮肤。

星图转场仅缩放星系内容，固定概览底板、标题底板和画布裁剪；描述框标题与费用共用居中标题行。正常预算数字读取主题 `.ability-interface-budget`、`.ability-tooltip-budget` 的文字色，状态警告色仍保留。

原版主题转场检查源码 `TransitionUISmokeTest`：

专项启动脚本已清理，测试源码保留；运行前需配置对应测试开关和独立游戏目录。

该专项覆盖两条命途往返、固定标题底板、描述框标题留白；仍通过游戏组件 API 操作，不控制系统输入。
