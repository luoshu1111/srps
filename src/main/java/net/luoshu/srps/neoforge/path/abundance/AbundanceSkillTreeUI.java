package net.luoshu.srps.neoforge.path.abundance;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.List;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeUI;
import net.minecraft.world.entity.player.Player;

// 丰饶命途独立技能树入口，仅装配已有能力与预留节点。
public final class AbundanceSkillTreeUI {
    private AbundanceSkillTreeUI() {}
    public static UIElement create(Player player) {
        return PathSkillTreeUI.create(player, PathType.ABUNDANCE, List.of(
            new PathSkillTreeUI.Node(10, "药王慈怀", "生命不满且10秒未受击获得生命恢复I，20秒提高到II"),
            new PathSkillTreeUI.Node(20, "实际治疗检测", "实际治疗刷新检测窗口；回血强化专长×1～4，不主动回血"),
            new PathSkillTreeUI.Node(30, "通用词条库", "解锁通用词条；购买档位后在能力编辑中连接接口"),
            new PathSkillTreeUI.Node(40, "专有词条库", "概率回血、回血扩散、生机催化；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")));
    }
}
