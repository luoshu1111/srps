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

节点专属归属是 `PathNodeType` 的 `Function<P,PathType>` 参数，返回 `null` 表示通用。当前声明位于 `SrpsAbilityNodes`：

```java
public static final PathAbilityDesign.Kind HEAL =
    builtin(BuiltinNode.HEAL, settings -> SrpsPaths.ABUNDANCE);
public static final PathAbilityDesign.Kind SUPPORT =
    builtin(BuiltinNode.SUPPORT, settings -> SrpsPaths.TRAILBLAZE);
public static final PathAbilityDesign.Kind MOTION =
    builtin(BuiltinNode.MOTION,
        settings -> settings.preset() % 2 == 0 ? SrpsPaths.TRAILBLAZE : null);
```

所有档位共用此声明；服务端和水印读取相同实例归属。调整归属只改这处配置。

## 新增图节点

定义不可变参数 record 及 Codec，然后实现 `PathGraphNode<P>`，在 `SrpsAbilityNodes` 加一条 `Kind.register(new YourNodeDefinition(...))`。定义提供：

- 类型 ID、职责、参数默认值、输入输出契约及专属归属。
- `advance` 和 `validateSource`：检查沿途上下文与来源要求。
- `execute`：接受本次执行上下文和分支 Frame，返回下一帧；返回 null 停止该分支。
- 名称、说明、图标、费用、所需与提供参数、参数控件；需要自动补齐时声明补齐前缀。

参数面板统一渲染 `Choice` 和 `NumberControl`。定义中的回调返回新的节点实例，服务端再次通过类型 Codec、归属和图校验。判定节点声明 `judgment` 与 `matches`，自动进入接口判定目录；接口和画布保存同一种类型参数，不增加条件枚举。

现有 `BuiltinGraphNode`、`BuiltinNodeParameters`、`BuiltinNodeSettings` 封装原有18种节点的数字档位行为，`BuiltinNode` 仅是这些内置实现的内部索引。新增语义节点直接注册新的定义，不继续扩充这组内置适配类，也不需要给图模型添加 case。

试玩组合位于 `BuiltinAbilityPresets`，使用已注册节点的类型引用构建。通用预设服务通过 `storeMissing` 批量补入内容，保留已有同名预设，容量检查通过后一次提交；增加样例不修改存档和分享服务。

## 触发器参数与事件

`Trigger.Instance<P>` 保存独立参数，`allowed` 控制当前开放边界，`accepts` 判断本次事件数值。图规则、预设、网络和分享码保留实例参数，修改条件不会把来源参数重置为默认值。当前触发器参数均由定义锁定，界面只选择触发器和判定；未增加可调触发器参数界面。

血量变动使用 `ChangeDirection` 参数，当前注册默认正向并仅允许正向；负向属于参数契约，尚未开放。原有 `change_direction` 存档字段保留。`LivingHealthChangeMixin` 提供实际差值，`BuiltinAbilityEvents` 将内置伤害、移动、血量事件交给 `PathAbilityExecution.trigger`；执行器不按触发器 ID 分支。新增事件来源直接调用这个入口。

## 存储与边界

图节点保存完整 `PathNodeType.Instance<?>`，移动、编辑、复制、历史及分享保留类型参数。内置节点继续编码为原来的 `kind/id/x/y/preset`，范围节点继续包含 `range`；新节点的参数字段由自身 MapCodec 定义。现行 SRPS2 分享保持可读，不恢复退役内容或更早版本分享格式。

当前仍是无环图、单条流程边及隐式上下文，最多五个接口、每条路线八个节点。具名类型端口是注册契约，不等于已实现多数据边、任意输出绑定、循环调度或子图。新节点可以扩展当前执行框架，但新增这些运行模型仍属于独立功能。

## 验证

`testPathProgress` 包含 `ContentExtensionChecks`：运行时注册临时命途、带参数触发器、判定与结果节点，验证成长、主题、归属、控件回调、图编译、执行分发、NBT、网络、分享、重复注册和冻结边界。测试项不进入正式内容。

`build compileGameTestJava` 检查包路径、主题与所有源码；`runGameTestServer` 验证实际伤害、回血、移动、冷却、来源配置、编辑原子性和预设。客户端交互与视觉验证单独安排。
