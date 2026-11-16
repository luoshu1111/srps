package net.luoshu.srps.neoforge.system.skill;

import java.util.Map;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile;
import net.luoshu.srps.neoforge.registry.SrpsEntities;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class ImaginaryEnergyRelease {
    public static final int SHOT_INTERVAL_TICKS = 5;
    public static final double ENERGY_PER_SHOT = 1.0;
    public static final float PROJECTILE_SPEED = 1.5F;
    private static final int INPUT_TIMEOUT_TICKS = 30;
    private static final Map<ServerPlayer, ReleaseState> STATES = new WeakHashMap<>();

    private ImaginaryEnergyRelease() {}

    public static void register(IEventBus bus) {
        bus.addListener(ImaginaryEnergyRelease::tick);
        bus.addListener(ImaginaryEnergyRelease::logout);
    }

    public static void setHeld(ServerPlayer player, boolean held) {
        ReleaseState state = STATES.computeIfAbsent(player, ignored -> new ReleaseState());
        state.lastInput = player.tickCount;
        if (!held) {
            state.held = false;
            state.stopped = false;
            return;
        }
        if (!state.held) state.dimension = player.level().dimension();
        state.held = true;
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ReleaseState state = STATES.get(player);
        if (state == null || !state.held || state.stopped) return;
        if (!player.isAlive() || player.isSpectator() || player.hasDisconnected()
            || state.dimension != player.level().dimension()
            || player.tickCount - state.lastInput > INPUT_TIMEOUT_TICKS) {
            state.stopped = true;
            return;
        }
        double energy = PathData.getImaginaryEnergy(player);
        if (energy < ENERGY_PER_SHOT) {
            state.stopped = true;
            return;
        }
        if (player.tickCount < state.nextShot) return;
        var projectile = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), player.serverLevel());
        projectile.setOwner(player);
        projectile.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
        var direction = player.getLookAngle();
        projectile.shoot(direction.x, direction.y, direction.z, PROJECTILE_SPEED, 0.0F);
        state.nextShot = player.tickCount + SHOT_INTERVAL_TICKS;
        if (!player.serverLevel().addFreshEntity(projectile)) return;
        PathData.setImaginaryEnergy(player, energy - ENERGY_PER_SHOT);
        if (energy - ENERGY_PER_SHOT < ENERGY_PER_SHOT) state.stopped = true;
    }

    private static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) STATES.remove(player);
    }

    public static void onEntityHit(ImaginaryEnergyProjectile projectile, EntityHitResult hit) {}

    public static void onBlockHit(ImaginaryEnergyProjectile projectile, BlockHitResult hit) {}

    private static final class ReleaseState {
        private boolean held;
        private boolean stopped;
        private int lastInput;
        private int nextShot;
        private ResourceKey<Level> dimension;
    }
}
