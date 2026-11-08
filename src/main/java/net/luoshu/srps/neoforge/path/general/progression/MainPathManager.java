package net.luoshu.srps.neoforge.path.general.progression;

import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.PathType;

import net.luoshu.srps.neoforge.initial.SrpsEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;

// 服务端统一处理主命途选择、背离与风化诅咒。
public final class MainPathManager {
    private MainPathManager() {}
    public static void select(ServerPlayer player, PathType path) {
        path.requireEnabled();
        var state = PathData.get(player);
        var selection = state.selection().select(path);
        boolean leaving = state.selection().primary().isPresent() && state.selection().primary().get() != path;
        PathData.set(player, state.withSelection(selection));
        // if (leaving) curse(player);
    }
    public static void abandon(ServerPlayer player, PathType path) {
        path.requireEnabled();
        var state = PathData.get(player);
        PathData.set(player, state.withSelection(state.selection().abandon(path)));
        // curse(player);
    }
    private static void curse(ServerPlayer player) { player.addEffect(new MobEffectInstance(SrpsEffects.WEATHERING_CURSE, 1200, 0)); }
}
