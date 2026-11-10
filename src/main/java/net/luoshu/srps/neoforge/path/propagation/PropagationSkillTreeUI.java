package net.luoshu.srps.neoforge.path.propagation;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.List;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeUI;
import net.minecraft.world.entity.player.Player;

// 繁育命途独立技能树入口，仅装配已有能力与预留节点。
public final class PropagationSkillTreeUI {
    private PropagationSkillTreeUI() {}
    public static UIElement create(Player player) {
        return PathSkillTreeUI.create(player, PathType.PROPAGATION, List.of(
            new PathSkillTreeUI.Node(10, "生殖隔离失效", "空手右键成年且不在冷却的可繁殖生物，消耗其最大生命值的一半；扣除后必须存活"),
            new PathSkillTreeUI.Node(20, "繁殖检测", "自身天赋或喂食促成繁殖时触发；回血强化、防御提升专长均×1～2；20级仅一个接口"),
            new PathSkillTreeUI.Node(30, "通用词条库", "解锁通用词条；购买档位后在能力编辑中连接接口"),
            new PathSkillTreeUI.Node(40, "专有词条库", "意外繁育、词条遗传；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")));
    }
}
