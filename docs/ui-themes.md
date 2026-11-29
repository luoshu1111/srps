# 命途界面主题

命途星图、档案、技能树、能力编辑器共用 `PathUiSupport.finish`。右上角“外观”打开 LDLib2 主题面板，切换以点击位置为圆心，在 0.6 秒内圆形扩散至 UI 画布边缘，圆外保留旧主题、圆内显示新主题；减少动效时直接切换。不关闭 Menu、不重建组件树，也不清空编辑草稿、缩放或服务端绑定。

内置主题：`srps:astral` 星穹、`srps:vanilla` 原版。星穹保持原外观；原版使用浅灰外壳、石墨灰画布与低饱和中性灰交互色，星图单独使用更深的炭灰背景。面板、按钮、输入槽全部由 LDLib2 原生 `rect`、`border`、`group` 组合，无外部参考图集或复制贴图。参考图片仅用于研究层次与结构，不随项目或构建产物分发。星系、等级/节点图标、专属柔光及状态反馈保留；机械师主题已移除。

客户端 `srps-client.toml` 保存所选 `theme` 的 ID。主题字段 `solid_background` 默认为 `false`，`animated` 默认为 `true`。静态主题停用装饰扫描、图标旋转、星系公转和页面转场，保留悬停、选中反馈及背离长按计时。既有 `galaxyRotation` 偏好独立保留。系统属性 `srps.ui.reducedMotion` 可强制减少动效。

## 用玩家资源包添加主题

在命途界面打开「外观」，点列表末尾的加号。首页「常用」集中显示主题名称、主色、四个可选颜色和整页背景。只填写名称和主色即可保存。色相、饱和度和明度可分别拖动，也可以打开虚数能色盘或输入六位 RGB、染料色名。可直接独立指定底色、边框、文字和选中色。点「恢复自动配色」后，该项会重新随主色变化。

在「外观」列表按住 Ctrl 并左键点击资源包主题，可以编辑它的配色、背景、图标、透明度和样式。当前使用的主题也能打开编辑器。点「保存并应用」会在客户端 `resourcepacks` 中更新该主题的本地覆盖包，列表沿用原主题 ID。原包继续提供引用的图片、样式表和翻译。取消编辑会回到主题列表。

点「选择背景图片」导入整页背景，选图后会显示缩略图。「高级」集中放置图标、透明度、部件和资源包设置；在「高级 → 资源包」也可用资源 ID 指定整页背景。所有改动在「保存并应用」时一起导出。

| 分类 | 可编辑的内容 |
| --- | --- |
| 资源包 | 实心背景、动效、悬浮框背景模糊、自动基础配色、样式表、已注册的渲染器、资源包封面、主题说明和名称语言键。关闭自动基础配色可制作只采用显式覆盖或 LSS 的主题。 |
| 部件颜色 | 每个部件和交互状态使用独立色盘与 RGB 输入框。设置统一选中色时，受其覆盖的部件会显示提示。 |
| 图标 | 默认批量改色。拖动整套主色会一起生成轮廓、阴影、中间色、高光和强调色，预览同时显示多个节点与触发器。也可独立调整色阶和状态色。要替换某张 PNG 时再打开「单个图标例外」。 |
| 部件贴图 | 选择部件后可导入 PNG 或引用已有纹理资源 ID。 |
| 部件不透明度、图案反色 | 每页并排显示多个部件的调节行，拖动滑块或输入 0 至 100 的百分数，按图案独立开关反色。 |
| 附加资源 | 在搜索框输入完整的目标资源 ID，选中加号条目后导入文件。例如 `example:textures/gui/rim.png` 可供自写 LSS 引用。 |
| 名称与说明翻译 | 按语言填写主题名称和说明，也可以输入扩展语言代码。 |

样式表可选客户端已有的 LSS、导入本地文件，也可点「直接编辑 LSS…」在游戏中编写。导入的图片、样式表和附加文件都会写入 ZIP。直接引用资源 ID 会保留引用，接收方需要提供该资源的模组或资源包。部件颜色、贴图、透明度、反色和图标替换也接受扩展模组的自定义键。

点击「保存并应用」会在当前客户端的 `resourcepacks` 目录生成一个独立 ZIP，自动启用并切换到新主题。同名主题会分别保存。可以把 ZIP 复制给另一个装有 srps 的客户端，在 Minecraft 资源包列表启用后，从「外观」中选择。

内置可选资源包[「紫暮日冕」](../src/main/resources/resourcepacks/violet_corona)默认停用。在 Minecraft「选项 → 资源包」中启用，再到命途界面右上角的「外观」选中日食图标。它以紫暮日食为背景，用淡金色标记主操作与选中项。

<details>
<summary>紫暮日冕的配图与生成提示</summary>

[背景](../src/main/resources/resourcepacks/violet_corona/assets/violet_corona/textures/gui/eclipse.png)和[图标](../src/main/resources/resourcepacks/violet_corona/pack.png)由内置 imagegen 生成。

Landscape 16:9 background texture for a Minecraft pixel-art astronomy interface, elegant retro observatory print. A violet-black moon just eclipses a yellow sun high in the right third around (76%, 40%). A sharp slim lemon-yellow crescent corona with a brighter diamond bead at the upper right, plus tiny irregular spokes. The rest of the sky is aubergine purple with sparse lilac stars. Two or three angular low violet mountain ridges along the bottom eighth, a quiet distant lavender horizon. Left half mostly empty very dark purple, low contrast for overlaying controls. Compose as considered hand-pixelled 320x180 artwork: crisp stepped silhouettes, large unbroken areas, restrained ordered dithering at shadow edges, luminous buttery yellow against violets. No red, orange, blue or neon pink. Small bright region only at corona, calm atmosphere. No text, border, HUD, typography, charts or watermark.

Single square 1:1 Minecraft resource pack icon. Crisp small pixel-art emblem, designed on a coarse 16-by-16 pixel grid and enlarged edge-to-edge using nearest neighbor. A round rich violet moon eclipses a bright pale golden-yellow sun, leaving a bold irregular gold crescent down the right side and across the top. A tiny ivory diamond flare with four pointed rays breaks the upper-right edge. Keep the night half of the disk visibly medium purple against a much darker aubergine square sky; lower left a single thin lavender rim curves around the disk. Big disk centered, fills 75% of square; the golden crescent at least 2 logical pixels thick. Almost flat solid shapes, deliberate 1-pixel stair steps, luminous iconic silhouette recognizable at tiny 16px resolution, no border, no text or lettering, no clouds, no landscape, no busy stars, no gradients.

</details>

内置资源包「玫瑰星轨」随模组自动加载。打开命途界面右上角的「外观」，界面正中央会展开主题图标列表。资源包主题优先显示包根目录的 `pack.png`，悬停显示主题名称和描述。点图标即可换肤并保存，描边标出当前主题。右键、点外侧或按 Esc 都会收起列表，回到当前命途页面。

复制[粉色示例包](../src/main/resources/resourcepacks/rose_orbit)到游戏的 `resourcepacks` 目录。文件夹和 ZIP 均可使用，包的根目录应直接包含 `pack.mcmeta` 和 `assets`。沿用示例时，只换 `assets/rose_orbit/textures/gui/orbit.png` 就能更换主题背景。要和示例同时出现在列表里，改用自己的命名空间，并同步修改 JSON 内的资源 ID。

| 文件 | 用途 |
| --- | --- |
| `assets/<命名空间>/srps/ui_theme/<主题名>.json` | 注册可选主题，ID 为 `<命名空间>:<主题名>` |
| `assets/<命名空间>/textures/gui/*.png` | 提供背景和部件贴图 |
| `assets/<命名空间>/lang/{zh_cn,en_us}.json` | 提供主题名称的双语翻译，可用 `<名称键>.description` 单独描述一个主题。省略时取提供该主题的资源包的 `pack.mcmeta` 描述 |

### 用一个色名注册主题

`name` 是双语语言文件中的名称键。加一个 `palette` 色名就能生成面板、文字、图标、普通按钮、选中态和禁用态的配色。下面就是一份完整的粉色主题定义。

```json
{
  "name": "rose_orbit.theme.rose",
  "palette": "pink"
}
```

颜色可填写 Minecraft 的 16 个染料色名，例如 `pink`、`purple`、`cyan`、`light_blue`，也可填写六位 RGB，开头的 `#` 可省略。生成的主题默认使用深底，文字会按底色选择明暗。原有主题可以继续直接使用 `colors`。

想用浅底或另外指定框色时，把 `palette` 改为对象即可。只有 `accent` 主色必填，`surface` 控制面板基色，`frame` 控制普通框线，`text` 控制普通文字。比如 `"palette": {"accent": "purple", "surface": "white", "frame": "gray"}` 会得到浅底灰框的紫色主题。具体部件可再用 `"colors": {"tooltip_frame": "orange"}` 单独覆盖。

显式填写 `palette.highlight` 可统一特殊颜色。技能树选中环、选框、选中端口和连线、展开箭头的选中态、图标强调色、悬浮框需求文字，以及页面和物品描述框中的按键名都使用这个值。它优先于这些部件的旧颜色字段。省略 `highlight` 时仍可逐项配色。选中环和画布颜色接近时，框架自动添加细描边，也可用 `colors.level_selected_outline` 指定描边色。

`background_image` 将整张 PNG 铺到主页面的装饰层。可直接复制[完整粉色示例](../src/main/resources/resourcepacks/rose_orbit/assets/rose_orbit/srps/ui_theme/rose.json)。资源包省略 `stylesheet` 时使用公共基础样式，省略 `renderer` 时使用 `srps:plain`。

有背景图的主题可加 `"blur_tooltip_background": true`。命途界面或主题物品的悬浮说明出现时，只有说明框覆盖的区域会柔化，文字和图标保持清晰。默认关闭。`opacity.tooltip_background` 控制物品与饰品提示的底板，已有主题继续使用此字段。命途界面的描述框默认使用实心底板，可用 `opacity.path_tooltip_background` 独立调整。例如设为 `0.7` 时，节点描述框会透出柔化后的背景。两类提示仍共用 `tooltip_background` 的颜色与贴图。

### 替换局部图片与调整透明度

在同一份主题 JSON 中，`images` 可按部件替换贴图，`icons` 可按原图资源 ID 替换单个图标，`opacity` 单独设置底板的不透明度。三个字段都可省略。下面的片段来自粉色示例。

```json
{
  "name": "rose_orbit.theme.rose",
  "images": {
    "socket_background": "rose_orbit:textures/gui/socket.png"
  },
  "icons": {
    "srps:textures/ui/ability_rules/health_change.png": "rose_orbit:textures/gui/health_change.png"
  },
  "opacity": {
    "tooltip_background": 0.72,
    "tooltip_header": 0.18,
    "tooltip_section": 0.24
  }
}
```

`images` 使用下方色板中的底板、边框、分隔线、滚动条、滑块和按钮状态名。例如 `panel`、`canvas`、`button_background`、`button_hover`、`button_frame`、`node_icon_background`、`tooltip_background` 都能各用一张 PNG。同名图片优先于底色，整图随部件尺寸拉伸。框线图请保留透明中心，按钮的悬停、按下、禁用可分别配图。`opacity` 从 0（透明）到 1（不透明），与该部件的图片或颜色搭配使用。描述框的底板、标题区和参数区也可只填不透明度，文字和框线各自绘制。

`icons` 的键和目标都写完整的 PNG 资源 ID。触发器通常位于 `textures/ui/ability_rules/`，能力和条件节点通常位于 `textures/ui/ability_nodes/`。同一原图在选择列表、接口槽和画布中共用替换结果。新图整张显示在 16×16 的图标区域，推荐使用 16×16 透明 PNG。单图替换保留新图自带色板，悬停、选中和禁用仍使用主题状态色。

### 重载与覆盖

启用、禁用资源包或按 F3+T 后，客户端重新读取定义和图片，已打开的外观面板也会更新列表。资源包主题具有最高的同 ID 外观优先级，其次是世界数据包、Java 注册和内置后备定义。多个资源包提供同路径文件时，Minecraft 资源包列表中位置较高的包优先。关闭资源包后按相同 ID 重新解析，所选主题不可用时暂用星穹并保留配置中的 ID。

示例配图由内置 imagegen 生成。[查看原图](../src/main/resources/resourcepacks/rose_orbit/assets/rose_orbit/textures/gui/orbit.png)

<details>
<summary>示例配图生成提示</summary>

横向 16:9 游戏像素插画。深梅紫的夜空里，一颗带玫瑰粉光环的行星悬在画面右侧，细小星点和几道淡粉星轨散向左边。左半部留暗，整体低对比，方便叠放界面文字。保留清晰的像素轮廓和有限色阶。满幅画，无文字、边框、界面或水印。

</details>

## 世界数据包与高级样式

注册表为 `srps:ui_theme`。世界数据包和客户端资源包支持同样的 `name` 与 `palette` 简写。NeoForge 动态注册表向客户端同步主题和使用的样式表 ID。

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

`stylesheet` 指定的主题 LSS 优先于公共样式和 JSON 自动配色。只需写要改的部件和属性。例如，下面这条规则只换滑杆手柄的常态底色，轨道、填充和手柄的悬停色继续使用 JSON 配色。

```css
.ability-slider .__slider_handle__ {
    base-background: rect(#4eabcd);
}
```

主题 LSS 可以用 `var(--srps-highlight)` 引用同一特殊色，例如 `overlay: border(-1, var(--srps-highlight));`。复用同一份 LSS 的主题各自读取自己的颜色。

同一份主题 LSS 内仍按 LDLib2 的选择器优先级匹配，同等优先级时后写的声明生效。`.path-themed` 可用来限定作用范围。以下示例给三个页面的外壳设置 LDLib2 九宫格贴图，原图为 16×16，边缘各 3 像素。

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

数据定义可选 `colors` 和 `inverted_patterns`。先由 `palette` 生成部件配色，再按 `colors` 中的字段逐项覆盖。两处都支持染料色名和六位 RGB。底板和框线可通过 `images` 和 `opacity` 分别换图和设置不透明度。主题将这些角色转为 LDLib2 原生样式。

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
| 页面和画布 | `page_background` 壳底、`panel` 卡片底、`canvas` 画布底、`grid_line` 细网格、`grid_accent` 主网格、`divider` 操作区分隔线。背景图绘制在壳底之上 |
| 框线 | `frame` 为公共框色。`page_frame`、`panel_frame`、`button_frame` 分别覆盖整页、卡片和普通按钮的框色。节点、插槽和悬浮框还能覆盖各自的框色 |
| 文字层级 | `title_text` 标题、`text` 正文及档案数值、`muted_text` 辅助说明 |
| 普通按钮 | `button_background`、`button_hover`、`button_pressed`、`button_text`、`button_disabled`、`button_disabled_text` |
| 参数选项列表 | 列表使用 `input_background` 和 `input_frame`。普通参数选项共用普通按钮配色，选中后使用 `primary_background`、`primary_hover`、`primary_pressed`、`primary_text` 及 `selection_frame` |
| 主操作和选中页签 | `primary_background`、`primary_hover`、`primary_pressed`、`primary_text`。升级箭头也取主操作字色 |
| 输入和浮窗 | `input_background`、`input_frame`、`input_text` 控制输入区和下拉选择。`popup_background`、`popup_frame` 控制节点选择、参数浮窗和下拉列表 |
| 能力节点与技能接口 | `node_background`、`node_frame`、`node_title`、`node_text` 控制卡片。`budget_text` 为正常费用字色，临界、耗尽与超支仍显示状态色 |
| 接口槽和图标底板 | `socket_background`、`socket_frame` 控制接口槽。`node_icon_background`、`node_icon_hover`、`node_icon_pressed` 控制节点、触发器和条件按钮的背板。`node_icon_selected` 控制已选触发器和条件底板。`node_icon_frame` 控制图标框，`node_icon_disabled`、`node_icon_disabled_frame` 控制锁定底板和框线。`selection_frame` 控制普通图标和参数选项的选框 |
| 像素图案 | `icon_outline` 轮廓、`icon_shadow` 阴影、`icon_midtone` 中间色、`icon_highlight` 高光、`icon_accent` 强调色，分别替换原图中的对应色阶。透明像素和其他颜色保留。`icon_tint`、`icon_hover_tint`、`icon_selected_tint`、`icon_disabled_tint` 是图案的常态、悬停、选中、禁用乘色，`FFFFFF` 表示显示图案原色 |
| 连接点 | `port` 常态底色、`port_frame` 边框、`port_hover` 悬停、`port_pressed` 按下、`port_selected` 选中源、`port_disconnect` 待断开 |
| 悬浮说明 | `tooltip_background` 底色、`tooltip_frame` 外框、`tooltip_header` 标题区底色、`tooltip_section` 参数区底色、`tooltip_divider` 分隔线、`tooltip_title` 标题字、`tooltip_text` 正文、`tooltip_hint` 辅助文字、`tooltip_required` 需求文字。警告和危险操作保留各自的提示色 |
| 技能树圆环和分支 | `level_locked` 锁定、`level_available` 可取得、`level_owned` 已取得、`level_selected` 选中、`level_hover` 高光、`level_rim` 分支外环、`level_text` 等级数字、`milestone_text` 里程碑数字 |
| 滚动条 | `scroll_track` 轨道、`scroll_thumb` 滑块、`scroll_hover` 悬停、`scroll_pressed` 按下 |
| 普通连线 | `wire_normal`，统一技能树主干、分支与能力节点图的普通连线及连线预览，保留预算与连接状态色 |
| 能力图连线 | `graph_wire` 可覆盖能力图的普通线色，`graph_wire_selected` 可突出当前连线源。预算告警和待断开状态优先 |
| 虚数能轮盘 | `wheel_surface`、`wheel_hover` 控制扇区底色与悬停色。外沿沿用 `port`、`port_selected`，文字沿用 `wire_normal`。轨迹使用预设的光束色 |
| 快捷键文字 | 页面及物品描述框的 Shift、Ctrl、Alt 和绑定键共用 `palette.highlight`。省略该字段时，`colors.key_hint` 控制页面按键，`colors.tooltip_key_hint` 可为浮窗单独配色。周围的说明文字沿用正文或辅助文字色。 |
| 滑块 | `slider_track`、`slider_fill`、`slider_handle`、`slider_hover`、`slider_pressed`、`slider_tick` |
| 展开箭头 | `expand_normal`、`expand_hover`、`expand_selected`、`expand_disabled` |
| 单色图案 | `path_logo` 档案/相性命途标志、`watermark` 专属节点水印、`tooltip_watermark` 悬浮框水印（默认沿用 `watermark`）、`emblem` 普通徽记、`action_icon` 操作线条、`toolbar_icon` 编辑工具栏线条、`action_icon_hover` 和 `action_icon_disabled` 图形按钮状态、`galaxy_logo` 星图标志、`galaxy_emblem` 星图徽记 |

图案先按 `inverted_patterns` 反色，再应用同名显式颜色。星图使用独立键。等级图形在绘制时读取当前主题的状态色，档案预览和可操作的技能树共用此规则。节点像素原画由 PNG 提供，专属柔光使用所属命途的色板。Java 主题可使用 `PathUiTheme` 的七参数构造器依次传入名称、样式、渲染器、色板、反色列表、`solidBackground`、`animated`。原有三参数和五参数构造器仍兼容，背景与动效默认分别为 `false`、`true`。

连接点和删除控件放在卡片内侧，收起与展开共用位置规则；展开用上下箭头区分状态。画布操作提示透明悬浮在画布底部，不占布局高度、不参与命中，显隐不改变编辑区域尺寸。Selector 的内联默认底图和箭头已清除，由公共主题与当前皮肤控制。

## Java 扩展

Java 注册也支持双参数主题，例如 `new PathUiTheme("example.theme.rose", DyeColor.PINK)`。它与资源包的 `"palette": "pink"` 共用配色规则。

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

`Surface` 区分整页框、小框和普通按钮框，对应稳定样式类 `.path-page-frame`、`.path-panel-frame` 和 `.path-button-frame`。在 LSS 中给这些类设置 `overlay: sprite(...)` 即可统一替换边框，边框 PNG 的中央留透明可透出控件原来的状态色。普通背景和按钮三态仍可分别用原生 LSS 修改。

`texture` 返回 LDLib2 `IGuiTexture`，可组合原版 GUI 精灵、动画或着色器。动画实现需尊重 `PathUiSkin.reducedMotion()`。`mount` 接收随页面生命周期管理的装饰容器，切换主题会清除旧子组件。相同 Java ID 重复注册会报错。

## 验证

`build/check` 继续执行 `verifyUiTheme`：页面 LSS 不得定义外观，`lss/themes/*.lss` 只允许外观属性，不得改变布局。`PathThemeChecks` 验证两个内置定义的 Codec、资源路径、缺省渲染器、非法 ID/RGB、反色隔离、透明度保留、背景/动效注册字段及旧定义默认值。

`PathThemeChecks` 也通过 Minecraft 客户端资源管理器挂载粉色示例包，验证主题发现、背景与部件贴图、中英文名称，以及禁用后清除、重新启用后恢复。

新版原版皮肤检查源码 `ThemeUISmokeTest`：

专项启动脚本已清理，测试源码保留；运行前需配置对应测试开关和独立游戏目录。

该专项应使用独立开发存档，截图位于游戏目录的 `screenshots/theme-*.png`。它通过游戏组件 API 操作，不移动系统鼠标、模拟系统按键或切换窗口焦点。覆盖新版原版皮肤的星图、外观面板和主题选中状态、注册定义的实心/静态、档案、技能树、参数、临时 Java 配色主题的实时换肤与节点选择；断言换肤前后 Menu 和未确认滑块实例不变，随后确认参数仍能服务端保存。它不替代完整玩法回归，也不测试原皮肤。

星图转场仅缩放星系内容，固定概览底板、标题底板和画布裁剪；描述框标题与费用共用居中标题行。正常预算数字读取主题 `.ability-interface-budget`、`.ability-tooltip-budget` 的文字色，状态警告色仍保留。

原版主题转场检查源码 `TransitionUISmokeTest`：

专项启动脚本已清理，测试源码保留；运行前需配置对应测试开关和独立游戏目录。

该专项覆盖两条命途往返、固定标题底板、描述框标题留白；仍通过游戏组件 API 操作，不控制系统输入。
