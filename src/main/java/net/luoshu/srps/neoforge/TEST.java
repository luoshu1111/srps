package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID)
public final class TEST {
    private static final int REFILL_INTERVAL_TICKS = 100;

    private TEST() {}

    @SubscribeEvent
    public static void refillCreativeEnergy(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isCreative()
            || !player.isAlive() || player.tickCount % REFILL_INTERVAL_TICKS != 0) return;

        var state = PathData.get(player);
        double maximum = state.maxImaginaryEnergy();
        if (state.imaginaryEnergy() < maximum) PathData.set(player, state.withImaginaryEnergy(maximum));
    }
}
