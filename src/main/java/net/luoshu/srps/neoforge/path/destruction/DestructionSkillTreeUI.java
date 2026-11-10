package net.luoshu.srps.neoforge.path.destruction;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.List;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeUI;
import net.minecraft.world.entity.player.Player;

// 毁灭命途独立技能树入口，仅装配已有能力与预留节点。
public final class DestructionSkillTreeUI {
    private DestructionSkillTreeUI() {}
    public static UIElement create(Player player) {
        return PathSkillTreeUI.create(player, PathType.DESTRUCTION, List.of(
            new PathSkillTreeUI.Node(10, "毁灭意志", "生命低于70%/50%/30%分别获得短时抗性I/II/III，随生命实时调整"),
            new PathSkillTreeUI.Node(20, "生命不满检测", "生命不满持续刷新；增伤专长×1～2、回血强化专长×1～3；20级仅一个接口"),
            new PathSkillTreeUI.Node(30, "通用词条库", "解锁通用词条；购买档位后在能力编辑中连接接口"),
            new PathSkillTreeUI.Node(40, "专有词条库", "反伤、扩散反伤、概率回血；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")));
    }
}
