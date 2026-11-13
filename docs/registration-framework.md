# 内容注册框架

注册声明放在 `registry`，契约与通用服务放在 `system/path/general`，现有节点内容与事件桥接放在 `system/path/content`，各命途奖励放在 `system/path/<命途>`。共享菜单保留在 `ui`，客户端绘制保留在 `client/ui`。

## 注册入口

| 内容 | 声明位置 | 定义及公共消费者 |
| --- | --- | --- |
| 命途 | `SrpsPaths` | `PathType.register(id, PathDefinition)`；成长、开启说明、点数说明、技能树、开放状态及主题读取同一定义 |
| 触发器 | `SrpsTriggers` | `Trigger<P>` 声明归属、事件输出、参数 Codec、默认值、开放约束与事件数值匹配函数 |
| 图节点 | `SrpsAbilityNodes` | `Kind.register(PathGraphNode<P>)` 同时装配图身份与类型目录，列表、参数、校验和执行委托该定义 |

`SrpsRegistries.bootstrapContent()` 装配定义，应用启动随后冻结目录。重复 ID、未知 ID、冒用同名定义和冻结后的注册均失败。新增内容在对应注册类声明字段，不修改 `SrpsRegistries`、公共图模型或公共消费者；真正新增游戏行为仍须实现该定义的行为函数或事件来源。

`PathType`、`Trigger`、`Kind` 都是开放注册类型。内置常量从 `SrpsPaths`、`SrpsTriggers`、`SrpsAbilityNodes` 获取，业务代码不再依赖三组封闭枚举。存档和网络使用稳定字符串 ID，不保存注册顺序。

`ContentRegistry` 统一维护注册、冻结、查找与身份校验。`PathNodeRegistry` 复用这个目录，只增加节点实例分派编码，并保留 ResourceLocation 的默认命名空间规则。网络载荷位于 `network`，由主类显式注册。

## 命途与专属配置

`PathDefinition` 保存显示名、图标资源、开放状态、能力开放状态、五项成长权重、解锁说明、点数来源、技能树说明、事件装配函数、可选三色主题和默认相性。节点主题通过实例归属找到命途定义。

目前开拓和丰饶配置三色主题，丰饶为 `7B7B01 / CBC004 / FFEEA9`；其他命途保持 `Optional.empty()`，只显示各自已有图标，不绘制未配置的专属色彩层。不得回退到开拓颜色，也不填入推测颜色。

节点专属归属是 `PathNodeType` 的 `PathType` 类型级配置，`null` 表示通用；同一节点的所有分支和档位共用此设定。当前声明位于 `SrpsAbilityNodes`：

```java
public static final PathAbilityDesign.Kind HEAL =
    builtin(BuiltinNode.HEAL, SrpsPaths.ABUNDANCE);
public static final PathAbilityDesign.Kind SUPPORT =
    builtin(BuiltinNode.SUPPORT, SrpsPaths.TRAILBLAZE);
public static final PathAbilityDesign.Kind MOTION =
    builtin(BuiltinNode.MOTION,
        SrpsPaths.TRAILBLAZE);
```

所有档位共用此声明；服务端和水印读取相同实例归属。调整归属只改这处配置。

### 命途专属参数

`PathDefinition.parameters` 可选声明不可变的 `Parameter(ResourceLocation id, String label)` 列表，省略时为空；同一命途内重复 ID 拒绝注册。丰饶在 `SrpsPaths` 声明 `srps:erosion`，名称为“侵蚀”。新增命途参数只改命途注册声明，无需逐个修改节点或触发器。

`Trigger.pathParameters(path)` 按本次执行的命途固定提供这些参数，通用触发器同样适用；空触发器或归属不兼容时返回空列表。一旦命途注册参数，当前命途中可使用的全部节点、档位及接口条件均强制需求，不显示“可选”；合法来源为绿色，断线或来源不兼容时为红色缺失。合法执行必定持有，无需逐节点选择接入。触发器输出在连接合法节点或接口条件后亮绿，尚未连接时沿用未使用输出的灰色，不标记为可选。参数是否已有具体效果不改变需求与提供关系。

执行节点通过 `context.pathParameters()` 或 `context.hasPathParameter(id)` 查询；接口条件通过 `matches(player, node, parameters)` 接收同一来源的参数，默认委托原判定。这些只读参数属于本次命途执行，分支和等待续执行沿用同一快照，不占用数字、目标、位置等 Frame 字段，也不写入节点存档或分享码。专属参数与节点归属独立，通用节点在丰饶图内也能收到“侵蚀”。

命途参数可在注册时声明 `sourcePoints`、`contribution(node)`、`settle(player, points)` 和可选的 `sourceGrowth(level)`；只传 ID 与名称时仍保留无效果声明。来源基础点数加等级成长在激活开始时固定，技能树默认从相同注册声明显示总量和升级增量，注册的 `levelDescription(level)` 可提供不同成长模型的说明。`PathParameterSettlement` 为每次接口激活单独累加，所有同步与延迟分支结束后只结算一次。公共执行器不引用丰饶内容；侵蚀贡献和应用回调由 `SrpsPaths` 装配，持有状态独立保存，不借用事件数字槽。上下文取消同样结算已通过部分，玩家复制前先完成旧上下文结算；注册回调自行决定死亡或移除时的应用策略。丰饶的触发基础负荷为 0，等级只作单独保存、按指数曲线升级补差的固定底值；上下文只累加节点贡献，结算为跨死亡保存的长期侵蚀，不附加等级百分比，普通效果的到期不清除累计。节点通过 `PathGraphNode.tier(node)` 声明实际强度档位，模式选项、普通数值和费用不冒充档位。

丰饶侵蚀的计数、曲线、实测路线和兼容边界见[侵蚀机制](abundance-erosion.md)。

## 新增图节点

定义不可变参数 record 及 Codec，然后实现 `PathGraphNode<P>`，在 `SrpsAbilityNodes` 加一条 `Kind.register(new YourNodeDefinition(...))`。定义提供：

- 类型 ID、职责、参数默认值、输入输出契约及专属归属。
- `advance` 和 `validateSource`：检查沿途上下文与来源要求。
- `execute`：接受本次执行上下文和分支 Frame，返回下一帧；返回 null 停止该分支。
- `stacks(node, parameter)`：声明指定参数叠加到上游，默认 false。公共参数追踪将其视为读取上游，悬浮窗在对应提供参数右侧显示绿色左箭头；定义的校验与执行负责具体变换，不能只声明标记而不实现行为。
- 名称、说明、图标、费用、所需与提供参数、参数控件；需要自动补齐时声明补齐前缀。

参数面板统一渲染 `Choice` 和 `NumberControl`。定义中的回调返回新的节点实例，服务端再次通过类型 Codec、归属和图校验。判定节点声明 `judgment` 与 `matches`，自动进入接口判定目录；接口和画布保存同一种类型参数，不增加条件枚举。

`BuiltinGraphNode`、`BuiltinNodeParameters`、`BuiltinNodeSettings` 封装原有节点的数字档位行为，`BuiltinNode` 仅是这些内置实现的内部索引。方向由 `DirectionNode` 独立定义，保留 `direction` ID 和原有 `preset` 编号，新增目标位置选项。新增语义节点直接注册新的定义，不继续扩充这组内置适配类，也不需要给图模型添加 case。

试玩组合位于 `BuiltinAbilityPresets`，使用已注册节点的类型引用构建。通用预设服务通过 `storeMissing` 批量补入内容，保留已有同名预设，容量检查通过后一次提交；增加样例不修改存档和分享服务。

## 触发器参数与事件

`Trigger.Instance<P>` 保存独立参数，`allowed` 控制当前开放边界，`accepts` 判断本次事件数值。图规则、预设、网络和分享码保留实例参数，修改条件不会把来源参数重置为默认值。当前触发器参数均由定义锁定，界面只选择触发器和判定；未增加可调触发器参数界面。

血量变动使用 `ChangeDirection` 参数，当前注册默认正向并仅允许正向；负向属于参数契约，尚未开放。原有 `change_direction` 存档字段保留。`LivingHealthChangeMixin` 提供实际差值，`BuiltinAbilityEvents` 将内置伤害、移动、血量事件交给 `PathAbilityExecution.trigger`；执行器不按触发器 ID 分支。新增事件来源直接调用这个入口。

## 存储与边界

方块参数使用 `ValueType.BLOCK` 声明端口，运行值为 `PathBlockParameter(BlockPos pos, Optional<Entity> owner)`。`pos` 保存不可变的方块坐标快照，`owner` 可为空，仅表示实体归属，不改变位置，也不授予操作世界的权限。位置属于本次执行所在维度，不随实体移动。

执行入口用 `Frame.empty()` 创建初始上下文，节点通过输入帧的 `withValue`、`withTargets`、`withDirection`、`withCharge`、`withFilters`、`withBlock` 更新自己负责的字段。每次更新返回新帧并自动保留其余字段，构造器不对节点开放；新增参数时只需在 Frame 内维护复制逻辑，已有节点不必补传。目标列表保存不可修改的快照，分支间不共享可修改的列表。

参数在节点执行时覆盖，只影响当前分支的后续节点。常数、读取和事件数值可以替换已有数字，重置该数字的积攒校验状态，并断开旧积攒来源；旧积攒余额不会被新数字的动作扣除。取比例与积攒直接接收当前数字，不要求重新定义或先取比例；取比例可连续处理，包括动作输出的实际效果数字。同一数字仍不能串联多个积攒节点。自身、事件实体和范围选择可以替换已有目标，同时清除旧目标的环境筛选条件。方向、位置和方块沿用各自节点的覆盖规则；方块仍同时更新中心位置。覆盖不修改其他参数、已完成动作或同级分支，参数反馈按实际消费与覆盖关系显示。

`POSITION` 端口使用 `PathPositionParameter(Vec3 pos, Optional<Entity> owner)` 传递精确位置。通过 `Frame.withPosition(...)` 更新、`Frame.position()` 读取，`null` 表示未提供。`withBlock(...)` 同时提供方块中心位置，`Frame.block()` 保留方块坐标；后续取生物位置只覆盖位置，不改写原方块事件数据。两类运行参数均不保存到节点配置或分享。

当前仅 `DirectionNode` 的反向选项注册方向叠加：有上游方向时反转原方向，保留目标位置和水平变换；连续两次反向恢复原方向。没有上游方向时仍读取自身运动，要求移动触发。`Frame.hasDirection()` 区分未提供方向与显式零方向，其他参数更新保留该状态。目标位置方向接施加运动形成聚拢，插入反向则向外驱散；方向类型 ID、预设编号及存档字段不变。

`ENTITY_POSITION` 默认读取上游第一个任何生物的位置，没有目标时读取自己，也可设置为始终读取自己。保留上游目标。`ENTITY_TYPE_FILTER` 的三个选项分别保留玩家、非玩家活体生物、非活体实体；空结果停止分支。两类节点使用独立参数 Codec 和公共 Choice 控件。范围选择增加可选位置输入，有位置时覆盖原中心设置，并允许围绕已选目标重新选择范围；没有位置时仍使用自身或事件目标中心。

`ENTITY_BLOCK` 可选输入任何生物，未选择时默认自己，选项为脚下、头顶、看向、前后左右。脚下读取脚底紧邻坐标，头顶和四方读取实体包围盒外侧的方块坐标；四方跟随水平朝向，看向使用眼睛视线 5 格内的首个方块，忽略流体。非视线选项可以返回空气位置，视线未命中、目标失效或位置未加载时跳过对应目标。

`BLOCK_RANGE` 为通用注册器“范围选择方块”，必需输入位置，以精确位置为球心，按方块中心距离选取半径内所有方块，包含空气。半径默认 3 格，范围 0.01～8 格，使用独立 `radius` 参数及公共滑块；默认费用 3，按半径倍率计算且最多返还一半。每个已加载、世界高度内的方块分别输出独立上下文，仅更新方块参数，位置始终保留输入的范围中心。方块继承输入位置的 owner，其余参数保持不变，不强制加载区块。

`TRANSFIGURE` 为通用动作“幻化”，必需方块、可选数字，数字为持续秒数，默认 1 秒。成功后将新下落方块写入实体目标，失败停止分支；其余参数沿用输入。持续期间落地不提前还原，到期依次尝试当前位置、上、北、南、西、东、下，最多 7 个位置，全部失败则消失，始终不掉落物品。剩余时限随实体保存，区块卸载期间不计时。

幻化拒绝空气、无碰撞方块、不可破坏方块、活塞禁止移动的方块、方块实体和双格方块；转换前检查玩家建造权限、世界边界、加载状态与破坏事件。还原仅使用空气或流体位置，检查存活条件、实体碰撞、玩家权限及放置事件，不覆盖已有实体方块。玩家离线或离开维度时，以原玩家身份的 FakePlayer 执行同样的还原权限检查。

执行器通过 `executeFrames` 读取零到多个上下文；普通节点默认包装原 `execute`，`ENTITY_BLOCK` 按输入顺序逐个输出，每帧只保留当前实体，方块与中心位置的 owner 均指向它。下游分别执行，原输入与同级分支不变。同次激活共享节点冷却准入结果，避免第一个实体启动冷却后挡住其余实体；后续激活仍受原冷却约束。计数和积蓄仍沿用原节点状态。每次命途激活最多处理 32768 个节点执行及输出步骤，容纳最大方块范围及常规下游动作；嵌套范围或多分支超出时停止剩余目标并反馈，不回滚已生效结果。

`BLOCK_PLACE`、`BLOCK_INTERACT`、`BLOCK_BREAK` 为通用触发器，共用注册组 `block` 和一张图标；编辑器按注册组显示一个图标及三个文字选项。各选项保留独立稳定 ID，原有方块互动和破坏配置继续可读。组信息仅用于展示，不改变来源参数或服务端校验。

主手右键先记录本次尝试，关联随后发生的放置事件，在服务端刻末判定：发生放置时只触发放置选项，取消放置不回退为互动；没有放置时才触发互动。手持方块使用箱子等未发生放置的操作仍算互动。多方块放置沿用 NeoForge 的单次集合事件。破坏仍接入破坏前事件，不承诺世界修改已经完成。三个选项均提供方块及其中心位置，忽略已取消操作。`PathNodeFlow.position` 与触发器的 `hasPosition()` 共同参与来源校验和参数反馈。

图节点保存完整 `PathNodeType.Instance<?>`，移动、编辑、复制、历史及分享保留类型参数。内置节点继续编码为原来的 `kind/id/x/y/preset`，范围节点继续包含 `range`；新节点的参数字段由自身 MapCodec 定义。现行 SRPS2 分享保持可读，不恢复退役内容或更早版本分享格式。

当前仍是无环图、单条流程边及隐式上下文，最多五个接口，整张图最多24个节点、32条连线，不另设单路节点上限。合法的中间节点可以先连接，不要求预先补齐动作；“补齐”为可选操作，尚未接到动作的末端不执行。参数反馈沿完整路线追踪，不在第八个节点截断。具名类型端口是注册契约，不等于已实现多数据边、任意输出绑定、循环调度或子图。新节点可以扩展当前执行框架，但新增这些运行模型仍属于独立功能。


## 验证

`testPathProgress` 包含 `ContentExtensionChecks`：运行时注册临时命途、带参数触发器、判定与结果节点，验证成长、主题、归属、控件回调、图编译、执行分发、NBT、网络、分享、重复注册和冻结边界。测试项不进入正式内容。

`build compileGameTestJava` 检查包路径、主题与所有源码；`runGameTestServer` 验证实际伤害、回血、移动、冷却、来源配置、编辑原子性和预设。客户端交互与视觉验证单独安排。
