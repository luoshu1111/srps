package net.luoshu.srps.neoforge.system.path.general.progression;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.data.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import java.util.*;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID)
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

        return state;
    }
    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            var state = PathData.get(player);
            var updated = apply(state);
            if (!updated.equals(state)) PathData.set(player, updated);
        }
    }
    public static String condition(PathType path) {
        var lines = new ArrayList<String>();
        var conditions = specialConditions(path);
        for (int i = 0; i < conditions.size(); i++) lines.add((i + 1) + "，" + Texts.resolve(conditions.get(i)));
        if (hasFallback(path)) lines.add((conditions.size() + 1) + "，" + Texts.resolve(fallbackCondition()));
        return String.join("\n", lines);
    }
    public static String fallbackCondition() {
        return "srps.path_unlocks.text_1";
    }
    public static boolean hasFallback(PathType path) {
        return path.definition().fallbackUnlock();
    }
    public static List<String> specialConditions(PathType path) {
        return path.definition().unlockConditions();
    }
}
