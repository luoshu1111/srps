package net.luoshu.srps.neoforge.path.trailblaze;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.List;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeUI;
import net.minecraft.world.entity.player.Player;

// 开拓命途独立技能树入口，仅装配已有能力与预留节点。
public final class TrailblazeSkillTreeUI {
    private TrailblazeSkillTreeUI() {}
    public static UIElement create(Player player) {
        return PathSkillTreeUI.create(player, PathType.TRAILBLAZE, List.of(
            new PathSkillTreeUI.Node(0, "远行", "首次群系与首次维度奖励"),
            new PathSkillTreeUI.Node(10, "开拓的萌芽", "疾跑及疾跑跳跃不产生额外饱食度消耗；开拓主命途生效"),
            new PathSkillTreeUI.Node(20, "技能接口", "20级开放首个接口，费用达到配置上限后自动开放下一个；升级与费用成长分支均可提升；连接时选择触发器与修饰器，移动速度1.0～5.0在触发窗口内生效"),
            new PathSkillTreeUI.Node(30, "通用词条库", "点击上方通用库分支或进入能力编辑解锁档位；在能力编辑连接接口"),
            new PathSkillTreeUI.Node(40, "专有词条库", "虚数跃迁、水上行走、水下加速；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")));
    }
}
