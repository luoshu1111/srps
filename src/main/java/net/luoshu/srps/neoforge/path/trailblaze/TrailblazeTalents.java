package net.luoshu.srps.neoforge.path.trailblaze;

import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.path.general.PathType;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 开拓萌芽只免除主命途十级玩家的疾跑耗竭。
public final class TrailblazeTalents {
    private TrailblazeTalents() {}

    public static float sprintExhaustion(Player player, float original) {
        return player instanceof ServerPlayer && player.isSprinting()
            && PathData.getLevel(player, PathType.TRAILBLAZE) >= 10
            && PathGrowth.isActive(PathData.get(player), PathType.TRAILBLAZE) ? 0 : original;
    }
}
