package net.luoshu.srps.neoforge.system.skill;

import net.minecraft.tags.FluidTags;
import net.minecraft.core.Direction;
import java.util.*;
import net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile;
import net.luoshu.srps.neoforge.network.EnergyShortfallPayload;
import net.luoshu.srps.neoforge.network.EnergyHitPayload;
import net.luoshu.srps.neoforge.network.EnergyBeamEndPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.luoshu.srps.neoforge.registry.SrpsEntities;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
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
    private static final Map<ServerPlayer, EnergyHitPayload> HITS = new HashMap<>();

    private ImaginaryEnergyRelease() {}

    public static void register(IEventBus bus) {
        bus.addListener(ImaginaryEnergyRelease::tick);
        bus.addListener(ImaginaryEnergyRelease::logout);
        bus.addListener(ImaginaryEnergyRelease::flushHits);
    }

    private static void flushHits(ServerTickEvent.Post event) {
        HITS.forEach((player, hit) -> {
            if (!player.hasDisconnected() && player.level().dimension().equals(hit.dimension()))
                PacketDistributor.sendToPlayer(player, hit);
        });
        HITS.clear();
    }

    public static boolean setParticleRgb(ServerPlayer player, int red, int green, int blue) {
        if (!EnergyParticleColors.validChannel(red) || !EnergyParticleColors.validChannel(green)
                || !EnergyParticleColors.validChannel(blue)) return false;
        player.setData(SrpsPathData.ENERGY_PARTICLE_COLORS, new EnergyParticleColors(red, green, blue));
        return true;
    }

    public static void setHeld(ServerPlayer player, boolean held) {
        ReleaseState state = STATES.computeIfAbsent(player, ignored -> new ReleaseState());
        state.lastInput = player.tickCount;
        if (!held) {
            state.held = false;
            state.stopped = false;
            state.warned = false;
            return;
        }
        if (!state.held) {
            state.shotProgress = 0;
            state.beamBurst++;
            state.dimension = player.level().dimension();
            state.scanPending = true;
        }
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
        double upkeepFraction = settings.frequency() / EnergyReleaseSettings.Axis.FREQUENCY.max;
        long baseUpkeep = Math.round(chargeableEnergy * radiusMultiplier * upkeepFraction);
        if (state.costedPath != settings.path()) {
            state.costedPath = settings.path();
            state.pathCostPercent = 100 + settings.path().extraCostPercent();
        }
        long costPercent = state.pathCostPercent;
        double tickCost = baseUpkeep * costPercent / 100.0;
        int speedCost = (int) Math.ceil(settings.speed() * LAUNCH_COST_PER_SPEED);
        double firingCost = (baseUpkeep + speedCost) * costPercent / 100.0;
        double energy = PathData.getImaginaryEnergy(player);
        state.shotProgress += (int) settings.frequency() * 2;
        boolean shotDue = state.shotProgress >= 20;
        state.shotProgress %= 20;
        double cost = tickCost;
        if (!canAfford(energy, tickCost)) {
            cost = 0;
        } else if (shotDue) {
            if (!canAfford(energy, firingCost)) state.stopped = true;
            else if (launch(player, settings, state)) {
                state.scanPending = false;
                cost = firingCost;
            }
        }
        double remaining = Math.max(0, energy - cost);
        if (remaining != energy) PathData.setImaginaryEnergy(player, remaining);
        if (!canAfford(remaining, tickCost)) state.stopped = true;
        boolean shortfall = !canAfford(remaining, firingCost);
        if (shortfall && !state.warned) EnergyShortfallPayload.send(player);
        state.warned = shortfall;
    }

    private static boolean canAfford(double energy, double cost) {
        return energy + 1e-9 >= cost;
    }

    private static int sampleCount(double radius) {
        double innerRadius = Math.min(radius, STANDARD_RADIUS_LIMIT);
        int samples = 1 + Math.max(4, (int) Math.ceil(1 + 4 * innerRadius * innerRadius));
        double outerArea = radius * radius - innerRadius * innerRadius;
        return samples + (int) Math.ceil(outerArea * 0.8);
    }

    private static boolean launch(ServerPlayer player, EnergyReleaseSettings settings, ReleaseState state) {
        var level = player.serverLevel();
        var aim = aim(player, settings);
        Vec3 origin = aim.origin(), direction = aim.direction(), right = aim.right(), up = aim.up();
        var projectile = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), level);
        projectile.setOwner(player);
        projectile.setPos(origin);
        projectile.shoot(direction.x, direction.y, direction.z, (float) settings.speed(), 0.0F);
        if (!settings.path().points().isEmpty()) projectile.follow(settings.path().worldPoints(origin, right, up, direction));
        projectile.showReleaseCube(settings, state.beamBurst);
        projectile.setEnergy(settings.energy(), settings.strength());
        projectile.setCollisionOffsets(collisionOffsets(player, aim, settings.radius()));
        if (!level.addFreshEntity(projectile)) return false;
        var primary = PathData.get(player).selection().primary().orElse(null);
        EnergyProjectileEffect effect;
        if (primary == SrpsPaths.TRAILBLAZE) effect = EnergyProjectileEffect.TRAILBLAZE;
        else if (primary == SrpsPaths.PRESERVATION) effect = EnergyProjectileEffect.PRESERVATION;
        else effect = null;
        if (effect != null) {
            long now = level.getGameTime();
            if (now >= state.nextPlayerEffectTick) {
                effect.startOnPlayer(player, settings.radius());
                state.nextPlayerEffectTick = now + 20;
            } else {
                projectile.startEnergyEffect(effect, settings.radius());
            }
        }
        if (state.scanPending) projectile.setBoxScan(PathAbilityExecution.previewBoxes(player, projectile.getId()));
        return true;
    }

    private static List<Vec3> collisionOffsets(ServerPlayer player, Aim aim, double radius) {
        if (radius == 0) return List.of(Vec3.ZERO);
        int count = sampleCount(radius);
        var offsets = new ArrayList<Vec3>(count);
        offsets.add(Vec3.ZERO);
        for (int i = 1; i < count; i++) {
            double distance = radius * Math.sqrt((double) i / (count - 1));
            double angle = i * GOLDEN_ANGLE;
            Vec3 offset = aim.right().scale(distance * Math.cos(angle)).add(aim.up().scale(distance * Math.sin(angle)));
            if (player.level().clip(new ClipContext(aim.origin(), aim.origin().add(offset), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                .getType() == HitResult.Type.MISS) offsets.add(offset);
        }
        return offsets;
    }

    private record Aim(Vec3 origin, Vec3 direction, Vec3 right, Vec3 up) {}

    private static Aim aim(ServerPlayer player, EnergyReleaseSettings settings) {
        boolean view = settings.frame() == EnergyReleaseSettings.Frame.VIEW;
        Vec3 direction = view ? player.getLookAngle().normalize() : new Vec3(0, 0, 1);
        Vec3 right = direction.cross(Math.abs(direction.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        if (view && !settings.path().points().isEmpty()) right = Vec3.directionFromRotation(0, player.getYRot() + 90);
        return new Aim(player.getEyePosition().add(0, -0.1, 0), direction, right, right.cross(direction));
    }

    public record Forecast(HitResult impact, int ticks) {}

    public static Optional<Forecast> predictFlight(ServerPlayer player) {
        var settings = player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS);
        var aim = aim(player, settings);
        var level = player.serverLevel();
        Vec3 pos = aim.origin(), direction = aim.direction();
        var points = new ArrayDeque<>(settings.path().worldPoints(pos, aim.right(), aim.up(), direction));
        var offsets = collisionOffsets(player, aim, settings.radius());
        double speed = (float) settings.speed();
        int ticks = 0;
        do {
            double distance = speed;
            float drag = level.getFluidState(BlockPos.containing(pos)).is(FluidTags.WATER) ? .8F : .99F;
            while (distance > 1e-7) {
                var step = ImaginaryEnergyProjectile.nextStep(points, pos, distance, direction);
                var end = pos.add(step);
                if (!level.hasChunkAt(BlockPos.containing(end))) return Optional.empty();
                var hit = ImaginaryEnergyProjectile.firstContact(level, player, pos, end, offsets, settings.radius(),
                    candidate -> candidate.canBeHitByProjectile() && !(candidate instanceof ImaginaryEnergyProjectile)
                        && !player.isPassengerOfSameVehicle(candidate));
                if (hit != null) return Optional.of(new Forecast(hit, ticks + 1));
                pos = end;
                double length = step.length();
                if (length < 1e-8) break;
                direction = step.scale(1 / length);
                distance -= length;
            }
            speed *= drag;
        } while (EnergyReleaseSettings.remainingEnergy(settings.energy(), settings.strength(), ++ticks) > settings.strength());
        return Optional.of(new Forecast(BlockHitResult.miss(pos, Direction.UP, BlockPos.containing(pos)), ticks));
    }

    private static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) STATES.remove(player);
    }

    public static void onProjectileFinished(ImaginaryEnergyProjectile projectile, Vec3 position, Entity target, double energy, BlockHitResult blockHit) {
        if (!(projectile.getOwner() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()
            || player.hasDisconnected() || player.level() != projectile.level()) return;
        if (player.connection != null) {
            Vec3 contact = target != null && position.equals(target.position()) ? beamContact(projectile, target) : position;
            if (blockHit != null || target != null) HITS.put(player, new EnergyHitPayload(player.level().dimension(), contact));
            EnergyBeamEndPayload.send(player, projectile, contact);
        }
        var cell = blockHit == null ? BlockPos.containing(position) : blockHit.getBlockPos();
        var eventPosition = new PathPositionParameter(position, Optional.empty(), Optional.of(projectile.level().dimension()), Optional.of(cell));
        var impact = ImaginaryEnergyImpact.capture(player, position, target, blockHit, projectile.boxScan());
        PathAbilityExecution.triggerParticle(player, target, energy, eventPosition, impact);
    }

    private static Vec3 beamContact(ImaginaryEnergyProjectile shot, Entity target) {
        Vec3 start = shot.position(), end = start.add(shot.getDeltaMovement());
        AABB box = target.getBoundingBox();
        if (box.contains(start)) return start;
        return box.clip(start, end).orElseGet(() -> {
            Vec3 near = box.inflate(0.3).clip(start, end).orElse(start);
            return new Vec3(Math.clamp(near.x, box.minX, box.maxX), Math.clamp(near.y, box.minY, box.maxY),
                Math.clamp(near.z, box.minZ, box.maxZ));
        });
    }

    private static final class ReleaseState {
        int shotProgress;
        private boolean held, scanPending;
        private boolean stopped;
        private boolean warned;
        private int lastInput;
        private int beamBurst;
        private long nextPlayerEffectTick;
        private ResourceKey<Level> dimension;
        private EnergyFlightPath costedPath;
        private long pathCostPercent;
    }
}
