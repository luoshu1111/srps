# 开拓传送节点

`srps:teleport` 为开拓专属结果节点，实体与位置输入均可选，实体默认自己，提供实际到达的位置。位置包含维度；未携带维度的旧位置参数仍按施放者所在维度解释。

在参数小窗中选择「锚点」，按背包、快捷栏或副手中的实际格位选中传送锚点，点击「绑定」，再确认节点设置。绑定后，物品说明会显示用于辨认锚点的八位编号。传送锚点不可堆叠，可从创造模式的功能性方块页或 `/give @s srps:teleport_anchor` 取得。

锚点模式把输入实体传送到绑定锚点的当前位置，并把实际到达位置传给下游。锚点随身时取携带者坐标，扔出时跟随物品实体，放置时取方块中心。正常挖回后，物品保留绑定。「命中 → 传送（锚点）」把被击中的目标送到锚点。「命中 → 自身 → 传送（锚点）」则把攻击者送到锚点。后接「方块范围」可以到达位置为中心选取方块。地面物品遵循原版销毁与消失规则，放置方块适合长期定位。锚点在普通容器内、随携带者离线或已销毁时，分支停止。服务端为每名玩家记录实际绑定过的锚点，导入预设后须拥有对应绑定。

常规传送可选择 Waystones 已激活目的地或使用传入位置。目的地优先级为所选石碑、上游位置、各实体当前位置。已选择但失效的石碑停止该分支，不悄悄改用其他目的地。石碑只保存 UUID，不保存名字或坐标，复制、分享、撤销和重新加载保留选择。执行时按施放者当前激活列表重新解析，并验证实际石碑仍存在。分享预设不会授予石碑访问权限。

Waystones 为可选依赖，当前编译和支持版本为 NeoForge 1.21.1 的 21.1.47 起、21.2 之前。未安装时仍可传入位置，已有石碑选择显示不可用。安装 Waystones 时仍需该模组自身要求的 Balm。通过公开 API 读取目的地，使用原版实体传送，不调用 Waystones 的经验扣除、费用配置或传送物品逻辑。所有经验字段保持不变，不修改全服石碑配置。

选择石碑时，节点会处理上游范围内的每个有效实体。优先使用石碑落点，后续目标在附近寻找能容纳自身且有支撑的空位，搜索范围随本批目标数扩大。幻化方块可以分别落地或堆叠。找不到可用位置的目标留在原处，下游接收成功传送的实体和首个到达位置。

沿用动作节点的实体权限保护，不允许借此移动受保护玩家或盟友；拒绝世界边界外、建筑高度外及碰撞方块内的落点。成功后清除速度和摔落距离，失败不执行下游。跨维度移动非玩家实体时，后续实体上下文更新为新实例。位置用于方块范围时，拒绝在施放者的不同维度错误读取同坐标方块。

开发环境通过 Gradle 的 `localRuntime` 自动加载 Waystones 与 Balm；IDE 重新加载 Gradle 项目后，客户端、服务端和 GameTest 运行配置均包含二者。版本集中在 `gradle.properties`，发布的 SRPS JAR 不捆绑这些依赖，Waystones 仍为可选联动。

验证：`runGameTestServer -PgameTestNamespaces=srps_teleport,srps_ui` 覆盖经验、位置输出、参数持久化、跨维度和菜单初始化。`-PgameTestNamespaces=srps_waystones` 覆盖真实激活列表、零经验传送和撤销激活后的重新校验。验证未安装联动的环境时，需临时移除这两项开发运行依赖；此前已在无联动环境验证。测试不操作桌面输入。

API 参考：[WaystonesAPI](https://github.com/TwelveIterationMods/Waystones/blob/1.21.1/common/src/main/java/net/blay09/mods/waystones/api/WaystonesAPI.java)、[Waystone](https://github.com/TwelveIterationMods/Waystones/blob/1.21.1/common/src/main/java/net/blay09/mods/waystones/api/Waystone.java)。

锚点使用项目提供的 jymd 模型、贴图和动画，由 GeckoLib 渲染。世界中的锚点占上下两格，绑定标识保存在下半格。Waystones 1.21.1 的[上游许可](https://github.com/TwelveIterations/Waystones/blob/1.21.1/LICENSE)标注 All Rights Reserved。石碑联动使用其公开 Java API，发布包仅包含 SRPS 自身的实现和资源。
