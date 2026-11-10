package net.luoshu.srps.neoforge.path.voracity;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.List;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeUI;
import net.minecraft.world.entity.player.Player;

// 贪饕命途独立技能树入口，仅装配已有能力与预留节点。
public final class VoracitySkillTreeUI {
    private VoracitySkillTreeUI() {}
    public static UIElement create(Player player) {
        return PathSkillTreeUI.create(player, PathType.VORACITY, List.of(
            new PathSkillTreeUI.Node(10, "贪吃", "满饱食度也可以进食"),
            new PathSkillTreeUI.Node(20, "进食检测", "完成食物、药水、牛奶等饮食时触发；回血强化、增伤专长均×1～2；20级仅一个接口"),
            new PathSkillTreeUI.Node(30, "通用词条库", "解锁通用词条；购买档位后在能力编辑中连接接口"),
            new PathSkillTreeUI.Node(40, "专有词条库", "暴食I、暴食II、暴食III；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")));
    }
}
