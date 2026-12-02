package net.luoshu.srps.neoforge.system.path.general.progression;

import net.minecraft.network.chat.Component;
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
    public static final int DESTRUCTION_EXP = 25;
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
        var conditions = new ArrayList<>(specialConditions(path));
        if (hasFallback(path)) conditions.add(Texts.component(fallbackCondition()));
        var lines = new ArrayList<String>();
        for (var condition : conditions) {
            lines.add(Texts.format("srps.unlock.numbered", lines.size() + 1, condition));
        }
        return String.join("\n", lines);
    }
    public static String fallbackCondition() {
        return "srps.path_unlocks.text_1";
    }
    public static boolean hasFallback(PathType path) {
        return path.definition().fallbackUnlock();
    }
    public static List<Component> specialConditions(PathType path) {
        return path.definition().unlockConditions();
    }
}
