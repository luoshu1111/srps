package net.luoshu.srps.neoforge.path.hunt;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.List;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeUI;
import net.minecraft.world.entity.player.Player;

// 巡猎命途独立技能树入口，仅装配已有能力与预留节点。
public final class HuntSkillTreeUI {
    private HuntSkillTreeUI() {}
    public static UIElement create(Player player) {
        return PathSkillTreeUI.create(player, PathType.HUNT, List.of(
            new PathSkillTreeUI.Node(10, "追猎", "各目标分别累计造成或受到的三次命中，10秒断档清零；标记60秒，隔墙可见"),
            new PathSkillTreeUI.Node(20, "伤害命中检测", "任何来源实体为玩家的实际伤害刷新检测窗口；增伤专长×1～4"),
            new PathSkillTreeUI.Node(30, "通用词条库", "解锁通用词条；购买档位后在能力编辑中连接接口"),
            new PathSkillTreeUI.Node(40, "专有词条库", "武器耐久瞬间恢复、箭矢返还、弹射物追踪；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")));
    }
}
