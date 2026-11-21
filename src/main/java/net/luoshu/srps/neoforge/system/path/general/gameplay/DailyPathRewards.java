package net.luoshu.srps.neoforge.system.path.general.gameplay;

import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class DailyPathRewards {
    private static final long DAY_TICKS = 24000;
    private static final long MORNING_TICKS = 1000;
    private static final String LAST_REWARD_DAY = "daily/primary_path";

    private DailyPathRewards() {}

    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
            || !player.isAlive() || player.isSpectator() || player.tickCount % 20 != 0) return;
        long time = player.server.overworld().getDayTime();
        if (Math.floorMod(time, DAY_TICKS) >= MORNING_TICKS) return;
        var state = PathData.get(player);
        var primary = state.selection().primary().filter(PathType::enabled).orElse(null);
        if (primary == null) return;
        long day = Math.floorDiv(time, DAY_TICKS);
        var history = player.getData(SrpsPathData.HISTORY);
        if (day <= history.counter(LAST_REWARD_DAY)) return;
        player.setData(SrpsPathData.HISTORY, history.withCounter(LAST_REWARD_DAY, day));
        PathRewards.credit(player, primary, state, 100);
    }
}
