package net.luoshu.srps.neoforge.system.skill;

import java.util.*;
import net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile;
import net.luoshu.srps.neoforge.registry.SrpsEntities;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityExecution;
import net.luoshu.srps.neoforge.system.path.general.ability.PathPositionParameter;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class ImaginaryEnergyRelease {
    private static final double LAUNCH_COST_PER_SPEED = 0.5;
    private static final double RADIUS_SURCHARGE = 0.5;
    private static final double WIDE_RADIUS_SURCHARGE = 0.1;
    private static final double STANDARD_ENERGY_LIMIT = 20;
    private static final double STANDARD_RADIUS_LIMIT = 1.5;
    private static final double GOLDEN_ANGLE = Math.PI * (3 - Math.sqrt(5));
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
        var settings = player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS);
        double standardRadius = Math.clamp(settings.radius() - 0.5, 0, STANDARD_RADIUS_LIMIT - 0.5);
        double wideRadius = Math.max(0, settings.radius() - STANDARD_RADIUS_LIMIT);
        double radiusMultiplier = 1 + RADIUS_SURCHARGE * standardRadius + WIDE_RADIUS_SURCHARGE * wideRadius;
        double chargeableEnergy = Math.min(settings.energy(), STANDARD_ENERGY_LIMIT)
            + 0.5 * Math.max(0, settings.energy() - STANDARD_ENERGY_LIMIT);
        double chance = settings.frequency() / EnergyReleaseSettings.Axis.FREQUENCY.max;
        long baseUpkeep = Math.round(chargeableEnergy * radiusMultiplier * chance);
        if (state.costedPath != settings.path()) {
            state.costedPath = settings.path();
            state.pathCostPercent = 100 + settings.path().extraCostPercent();
        }
        long costPercent = state.pathCostPercent;
        double tickCost = baseUpkeep * costPercent / 100.0;
        double energy = PathData.getImaginaryEnergy(player);
        if (!canAfford(energy, tickCost)) {
            state.stopped = true;
            return;
        }
        double cost = tickCost;
        if (chance >= 1 || player.getRandom().nextDouble() < chance) {
            int speedCost = (int) Math.ceil(settings.speed() * LAUNCH_COST_PER_SPEED);
            double firingCost = (baseUpkeep + speedCost) * costPercent / 100.0;
            if (!canAfford(energy, firingCost)) state.stopped = true;
            else if (launch(player, settings, sampleCount(settings.radius()))) cost = firingCost;
        }
        double remaining = Math.max(0, energy - cost);
        if (remaining != energy) PathData.setImaginaryEnergy(player, remaining);
        if (!canAfford(remaining, tickCost)) state.stopped = true;
    }

    private static boolean canAfford(double energy, double cost) {
        return energy + 1e-9 >= cost;
    }

    private static int sampleCount(double radius) {
        if (radius == 0) return 1;
        double innerRadius = Math.min(radius, STANDARD_RADIUS_LIMIT);
        int samples = 1 + Math.max(4, (int) Math.ceil(1 + 4 * innerRadius * innerRadius));
        double outerArea = radius * radius - innerRadius * innerRadius;
        return samples + (int) Math.ceil(outerArea * 0.8);
    }

    private static boolean launch(ServerPlayer player, EnergyReleaseSettings settings, int count) {
        var level = player.serverLevel();
        Vec3 origin = player.getEyePosition().add(0, -0.1, 0);
        boolean view = settings.frame() == EnergyReleaseSettings.Frame.VIEW;
        Vec3 direction = view ? player.getLookAngle().normalize() : new Vec3(0, 0, 1);
        Vec3 right = direction.cross(Math.abs(direction.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        if (view && !settings.path().points().isEmpty()) right = Vec3.directionFromRotation(0, player.getYRot() + 90);
        Vec3 up = right.cross(direction);
        var spawned = new ArrayList<ImaginaryEnergyProjectile>(count);
        for (int i = 0; i < count; i++) {
            Vec3 start = origin;
            if (i > 0) {
                double distance = settings.radius() * Math.sqrt((double) i / (count - 1));
                double angle = i * GOLDEN_ANGLE;
                start = origin.add(right.scale(distance * Math.cos(angle))).add(up.scale(distance * Math.sin(angle)));
                if (level.clip(new ClipContext(origin, start, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                    .getType() != HitResult.Type.MISS) continue;
            }
            var projectile = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), level);
            projectile.setOwner(player);
            projectile.setPos(start);
            projectile.shoot(direction.x, direction.y, direction.z, (float) settings.speed(), 0.0F);
            if (!settings.path().points().isEmpty()) projectile.follow(settings.path().worldPoints(start, right, up, direction));
            projectile.setEnergy(settings.energy(), settings.strength());
            if (!level.addFreshEntity(projectile)) {
                spawned.forEach(ImaginaryEnergyProjectile::discard);
                return false;
            }
            spawned.add(projectile);
        }
        return !spawned.isEmpty();
    }

    private static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) STATES.remove(player);
    }

    public static void onProjectileFinished(ImaginaryEnergyProjectile projectile, Vec3 position, Entity target, double energy, BlockHitResult blockHit) {
        if (!(projectile.getOwner() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()
            || player.hasDisconnected() || player.level() != projectile.level()) return;
        var cell = blockHit == null ? BlockPos.containing(position) : blockHit.getBlockPos();
        var eventPosition = new PathPositionParameter(position, Optional.empty(), Optional.of(projectile.level().dimension()), Optional.of(cell));
        var impact = ImaginaryEnergyImpact.capture(player, position, target, blockHit);
        PathAbilityExecution.triggerParticle(player, target, energy, eventPosition, impact);
    }

    private static final class ReleaseState {
        private boolean held;
        private boolean stopped;
        private int lastInput;
        private ResourceKey<Level> dimension;
        private EnergyFlightPath costedPath;
        private long pathCostPercent;
    }
}
