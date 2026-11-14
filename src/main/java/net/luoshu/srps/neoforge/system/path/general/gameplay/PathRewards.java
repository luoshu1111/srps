package net.luoshu.srps.neoforge.system.path.general.gameplay;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPathData;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathHistory;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.system.path.general.data.PathSelection;
import net.luoshu.srps.neoforge.system.path.general.data.PathState;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import java.math.BigDecimal;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.projectile.Projectile;

public final class PathRewards {
    private PathRewards() {}

    public static void grant(ServerPlayer player, PathType path, double base) {
        grant(player, path, base, PathProgress.MAX_PATH_EXP);
    }

    public static double amount(PathSelection selection, PathType path, double base, double cap) {
        if (!Double.isFinite(base) || base < 0 || !Double.isFinite(cap) || cap < 0)
            throw Texts.error("srps.path_rewards.text_1");
        return Math.min(cap, BigDecimal.valueOf(base).multiply(BigDecimal.valueOf(selection.multiplier(path))).doubleValue());
    }

    public static void grant(ServerPlayer player, PathType path, double base, double cap) {
        if (!path.enabled() || player.isRemoved() || base <= 0) return;
        PathState state = PathData.get(player);
        double amount = amount(state.selection(), path, base, cap);
        double next = BigDecimal.valueOf(state.progress(path).pathExp()).add(BigDecimal.valueOf(amount))
            .min(BigDecimal.valueOf(PathProgress.MAX_PATH_EXP)).doubleValue();
        PathData.setPathExp(player, path, next);
    }

    public static void unlock(ServerPlayer player, PathType path) {
        if (!path.enabled()) return;
        PathState state = PathData.get(player);
        if (!state.selection().unlocked().contains(path)) PathData.set(player, state.withSelection(state.selection().unlock(path)));
    }

    public static boolean first(ServerPlayer player, String category, String id) {
        PathHistory history = player.getData(SrpsPathData.HISTORY);
        if (history.contains(category, id)) return false;
        player.setData(SrpsPathData.HISTORY, history.remember(category, id));
        return true;
    }

    public static ServerPlayer killer(LivingEntity victim, DamageSource source) {
        var attacker = source.getEntity();
        if (attacker instanceof ServerPlayer player) return player;
        if (attacker instanceof TamableAnimal tame && tame.getOwner() instanceof ServerPlayer player) return player;
        if (attacker instanceof Projectile shot && shot.getOwner() instanceof ServerPlayer player) return player;
        return victim.getKillCredit() instanceof ServerPlayer player ? player : null;
    }

    public static long time(ServerPlayer player) {
        return player.server.overworld().getGameTime();
    }
}
