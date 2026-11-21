# 命途参照页

物品 ID 为 `srps:path_reference_page`。右键把该页的预设永久加入对应命途的预设列表，重复使用只提示已收藏。内置条目可导出，应用时沿用编辑器的解锁与档位校验。它拥有独立的收藏空间，不占玩家的 16 个自定义预设名额。

参照页放在物品栏或副手时，默认悬浮框显示预设中已接通路线的触发器与附加条件。对应事件发生且条件满足时才启动路线并扣除耐久。例如，“回锋”在受到伤害后反击攻击者，“复苏手记”在造成伤害后为自己恢复生命。玩家可以在解锁对应节点或开启命途编辑器之前使用它。每张纸有独立的计数、积攒、节点冷却与等待队列，一次事件命中同一张纸的多条路线只收一次耐久。耐久用尽后，该次已启动的效果会执行完毕。

鼠标悬停在参照页上时，按住 Shift 可查看尚未解锁的节点和档位。按住 Ctrl（macOS 上为 Command）可在指针处打开只读节点图。初始视角完整显示接口、节点和连线。每个已安装触发器对应一行接口，并列出配置的条件。节点卡片显示名称、已选模式和实际档位。在框内滚动滚轮可围绕指针缩放。放大后，向框边移动指针即可平移到图的对应边缘。缩至最小时恢复全图，松开预览键返回物品说明。

## 将编辑好的预设加入箱子

在已启用的数据包中新建 `data/<命名空间>/srps/reference_preset/<预设名>.json`。例如，将下面的内容保存为 `data/example/srps/reference_preset/healing_note.json`，即可把一份使用“复苏手记”译文和效果的预设加入箱子池。其注册 ID 为 `example:healing_note`，默认权重为 1。

```json
{
  "name": "reference_preset.srps.second_wind",
  "description": "reference_preset.srps.second_wind.description",
  "vector": "SRPS2:H4sIAAAAAAAACsWMQQrCMBBF7_LXg4SCm7mKZBHNmAbbTJmmopTcXQoVewN3__Meb8VTbM5awB1hCrUHI1yXEkO5CQiTySwVvCJZmPptFI0ygy8rcgSjlzCA8Mjl8F7g7uwIb3Dn3C_jmidITHvgbjqCYar15ECo-k003wi2DLtYLackttFcQRg15nsW26hvdBSKFvmT4Vv7AHE_ycNRAQAA"
}
```

- `name` 和 `description` 分别引用名称和描述的本地化键，可复用模组或资源包已有的键。新增译文时，将键值加入配套资源包已有的 `assets/<命名空间>/lang/zh_cn.json` 和 `en_us.json`。客户端按所选语言显示。省略字段时按注册 ID 推导 `reference_preset.<命名空间>.<预设名>` 和对应的 `.description` 键，子目录用点分隔。
- `vector` 可以直接粘贴命途编辑器导出的完整分享码，其中包含命途、触发器、条件和节点图。手工编辑时，也可写为包含 `path`、`graph` 和五个接口 `rules` 的对象。内置的[复苏手记](../src/main/resources/data/srps/srps/reference_preset/second_wind.json)使用分享码，[回锋](../src/main/resources/data/srps/srps/reference_preset/return_stroke.json)使用对象。
- 保存后重新进入世界或重启服务器。注册表会同步给客户端，箱子自动从预设池抽取，无需为新条目编写战利品表。可用 `/give @s srps:path_reference_page` 领取随机页验证。

原有数据包的顶层 `path` 加 `preset` 格式继续可用。

## 掉落与耐久

箱子每次生成战利品有 12% 概率附带一张参照页，适用于声明了箱子类型的战利品表，以及采用 `chests/` 路径的表。已生成内容的箱子保留原有物品。修改数据包中的 `data/srps/loot_modifiers/reference_chests.json` 可以调整概率。预设按各自的 `weight` 抽取，默认权重为 1，范围为 0～10000。权重 0 的条目不再掉落。

启动按节点数、接口修饰器数和额外分支数计算复杂度。单次耐久消耗为 `min(21, 1 + floor(sqrt(1.5 × (复杂度 − 1))))`。每张纸的满耐久在 `max(5, 3 × 单次消耗)` 到 64 之间抽取。描述框分别列出构筑占用的节点费用和实际启动消耗的耐久。

## 更新已发行的页

物品和收藏均保存稳定的预设 ID、适用命途和发行时的节点快照。旧快照能解码并通过校验时，继续执行原版构筑。替换或重命名节点后，可以保留预设 ID 和命途，在同一路径发布适配后的图。旧快照失去兼容性时会使用这个新定义。移除预设包后，仍能读取的旧快照可以独立使用。

若扩展模组完全移除了某种节点的执行代码，数据包作者需为原 ID 提供仍可执行的等效构筑。保存的快照包含节点配置，运行行为由已安装的节点实现提供。
