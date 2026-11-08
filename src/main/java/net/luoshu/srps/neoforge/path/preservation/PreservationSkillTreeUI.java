package net.luoshu.srps.neoforge.path.preservation;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.List;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.ui.PathSkillTreeUI;
import net.minecraft.world.entity.player.Player;

// 存护命途独立技能树入口，仅装配已有能力与预留节点。
public final class PreservationSkillTreeUI {
    private PreservationSkillTreeUI() {}
    public static UIElement create(Player player) {
        return PathSkillTreeUI.create(player, PathType.PRESERVATION, List.of(
            new PathSkillTreeUI.Node(0, "守护", "放置、格挡、首次护甲与袭击奖励"),
            new PathSkillTreeUI.Node(10, "存护意志", "每10秒补至2点伤害吸收护盾，不叠加；存护主命途生效"),
            new PathSkillTreeUI.Node(20, "防御减伤检测", "独立防御实际减伤后刷新增益，基础10秒，可购买分支延长；倍率1.0～3.0，防御最高9000"),
            new PathSkillTreeUI.Node(30, "通用词条库", "点击上方通用库分支或进入能力编辑解锁档位；在能力编辑连接接口"),
            new PathSkillTreeUI.Node(40, "专有词条库", "护甲耐久瞬间恢复、手持盾牌耐久瞬间恢复；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")));
    }
}
