package net.luoshu.srps.neoforge.path.nihility;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.List;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeUI;
import net.minecraft.world.entity.player.Player;

// 虚无命途独立技能树入口，仅装配已有能力与预留节点。
public final class NihilitySkillTreeUI {
    private NihilitySkillTreeUI() {}
    public static UIElement create(Player player) {
        return PathSkillTreeUI.create(player, PathType.NIHILITY, List.of(
            new PathSkillTreeUI.Node(0, "吞没命途", "开启虚无后，每次以100源点为单位转化")));
    }
}
