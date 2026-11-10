package net.luoshu.srps.neoforge.system.path.general.progression;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathState;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 玩家虚数能每二十刻恢复一点，死亡重生后从零恢复。
public final class ImaginaryEnergyRecovery {
    public static final int RECOVERY_INTERVAL_TICKS = 20;
    public static final double RECOVERY_PER_SECOND = 1;

    private ImaginaryEnergyRecovery() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ImaginaryEnergyRecovery::onPlayerTick);
        gameBus.addListener(EventPriority.LOWEST, ImaginaryEnergyRecovery::onClone);
    }

    public static PathState recover(PathState state) {
        return state.withImaginaryEnergy(Math.min(state.maxImaginaryEnergy(),
            state.imaginaryEnergy() + RECOVERY_PER_SECOND));
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()
            || player.tickCount % RECOVERY_INTERVAL_TICKS != 0) return;
        PathState state = PathData.get(player);
        PathState recovered = state.withImaginaryEnergy(Math.min(state.maxImaginaryEnergy(), state.imaginaryEnergy()
            + player.getAttributeValue(net.luoshu.srps.neoforge.registry.SrpsAttributes.ENERGY_RECOVERY)));
        if (!recovered.equals(state)) PathData.set(player, recovered);
    }

    private static void onClone(PlayerEvent.Clone event) {
        if (event.isWasDeath() && event.getEntity() instanceof ServerPlayer player) {
            PathData.set(player, PathData.get(event.getOriginal()).withImaginaryEnergy(0));
        }
    }
}
