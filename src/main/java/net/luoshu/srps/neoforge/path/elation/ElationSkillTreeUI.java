package net.luoshu.srps.neoforge.path.elation;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.List;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeUI;
import net.minecraft.world.entity.player.Player;

// 欢愉命途独立技能树入口，仅装配已有能力与预留节点。
public final class ElationSkillTreeUI {
    private ElationSkillTreeUI() {}
    public static UIElement create(Player player) {
        return PathSkillTreeUI.create(player, PathType.ELATION, List.of(
            new PathSkillTreeUI.Node(0, "新奇体验", "新食物、蛋糕、烟花与点燃奖励")));
    }
}
