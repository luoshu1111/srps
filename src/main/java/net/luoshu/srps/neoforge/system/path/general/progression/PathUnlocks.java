package net.luoshu.srps.neoforge.system.path.general.progression;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathState;
import net.luoshu.srps.neoforge.system.path.general.PathType;

// 统一命途点数保底开启规则与各命途的条件说明。
@net.neoforged.fml.common.EventBusSubscriber(modid = net.luoshu.srps.neoforge.SrpsNeoForge.MOD_ID)
public final class PathUnlocks {
    public static final double FALLBACK_EXP = 625;
    public static final double DESTRUCTION_EXP = 25;
    public static final double ELATION_EXP = 225;
    private PathUnlocks() {}
    public static PathState apply(PathState state) {
        for (var path : PathType.enabledValues()) {
            if (hasFallback(path) && state.progress(path).pathExp() >= FALLBACK_EXP && !state.selection().unlocked().contains(path))
                state = state.withSelection(state.selection().unlock(path));
        }
        // return net.luoshu.srps.neoforge.system.path.elation.ElationRewards.checkPoints(state);
        return state;
    }
    @net.neoforged.bus.api.SubscribeEvent
    public static void login(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            var state = PathData.get(player);
            var updated = apply(state);
            if (!updated.equals(state)) PathData.set(player, updated);
        }
    }
    public static String condition(PathType path) {
        var lines = new java.util.ArrayList<String>();
        var conditions = specialConditions(path);
        for (int i = 0; i < conditions.size(); i++) lines.add((i + 1) + "，" + conditions.get(i));
        if (hasFallback(path)) lines.add((conditions.size() + 1) + "，" + fallbackCondition());
        return String.join("\n", lines);
    }
    public static String fallbackCondition() {
        return "此命途点数余额达到625点";
    }
    public static boolean hasFallback(PathType path) {
        return path.definition().fallbackUnlock();
    }
    public static java.util.List<String> specialConditions(PathType path) {
        return path.definition().unlockConditions();
    }
}
