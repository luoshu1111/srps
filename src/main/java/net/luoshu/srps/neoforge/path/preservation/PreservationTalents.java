package net.luoshu.srps.neoforge.path.preservation;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.PathType;

import net.luoshu.srps.neoforge.initial.SrpsEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 存护主命途十级每十秒补充一次不叠加的伤害吸收护盾。
// @EventBusSubscriber(modid = "srps")
public final class PreservationTalents {
    public static final String READY_COUNTER = "preservation/will_ready";
    public static final int INTERVAL_TICKS = 200;
    private PreservationTalents() {}

    public static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && PathData.getLevel(player, PathType.PRESERVATION) >= 10
            && PathGrowth.isActive(PathData.get(player), PathType.PRESERVATION);
    }

    public static void refresh(ServerPlayer player) {
        if (!eligible(player)) {
            player.removeEffect(SrpsEffects.PRESERVATION_WILL);
            return;
        }
        var history = player.getData(SrpsPathData.HISTORY);
        if (!history.counters().containsKey(READY_COUNTER))
            player.setData(SrpsPathData.HISTORY, history.withCounter(READY_COUNTER, PathRewards.time(player) + INTERVAL_TICKS));
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        refresh(player);
        if (!eligible(player)) return;
        var history = player.getData(SrpsPathData.HISTORY);
        long now = PathRewards.time(player);
        if (history.counter(READY_COUNTER) > now) return;
        player.addEffect(new MobEffectInstance(SrpsEffects.PRESERVATION_WILL, INTERVAL_TICKS, 0, false, false, false));
        if (player.hasEffect(SrpsEffects.PRESERVATION_WILL) && player.getAbsorptionAmount() < 2) player.setAbsorptionAmount(2);
        player.setData(SrpsPathData.HISTORY, history.withCounter(READY_COUNTER, now + INTERVAL_TICKS));
    }
}
