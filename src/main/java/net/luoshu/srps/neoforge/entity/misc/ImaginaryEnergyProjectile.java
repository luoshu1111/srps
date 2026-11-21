package net.luoshu.srps.neoforge.entity.misc;

import net.luoshu.srps.neoforge.system.skill.BoxScan;
import net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyRelease;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import net.neoforged.neoforge.event.EventHooks;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

public final class ImaginaryEnergyProjectile extends ThrowableProjectile implements IEntityWithComplexSpawn {
    private static final byte END_PATH = 61;
    private final ArrayDeque<Vec3> waypoints = new ArrayDeque<>();
    private boolean pathDeflected;
    private double initialEnergy = EnergyReleaseSettings.DEFAULT.energy();
    private double strength = EnergyReleaseSettings.DEFAULT.strength();
    private int flightTicks;
    private boolean finished;
    private BoxScan boxScan;

    public BoxScan boxScan() {return boxScan;}
    public void setBoxScan(BoxScan scan) {boxScan=scan;}

    @Override
    public void onRemovedFromLevel() {
        if (boxScan != null) boxScan.finish();
        super.onRemovedFromLevel();
    }

    public void setEnergy(double initialEnergy, double strength) {
        this.initialEnergy = initialEnergy;
        this.strength = strength;
    }

    public double remainingEnergy() {
        return EnergyReleaseSettings.remainingEnergy(initialEnergy, strength, flightTicks);
    }

    public void follow(Collection<Vec3> points) {
        pathDeflected = false;
        waypoints.clear();
        waypoints.addAll(points);
        if (!waypoints.isEmpty()) setDeltaMovement(waypoints.element().subtract(position()).normalize().scale(getDeltaMovement().length()));
    }

    @Override
    public void sendPairingData(ServerPlayer player, Consumer<CustomPacketPayload> packets) {
        if (!waypoints.isEmpty()) super.sendPairingData(player, packets);
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        buffer.writeCollection(waypoints, FriendlyByteBuf::writeVec3);
        if (!waypoints.isEmpty()) buffer.writeVec3(getDeltaMovement());
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        waypoints.clear();
        waypoints.addAll(buffer.readCollection(FriendlyByteBuf.limitValue(ArrayList::new, buffer.readableBytes() / (3 * Double.BYTES)), FriendlyByteBuf::readVec3));
        if (!waypoints.isEmpty()) setDeltaMovement(buffer.readVec3());
    }

    public ImaginaryEnergyProjectile(EntityType<? extends ImaginaryEnergyProjectile> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() { return 0.0; }

    @Override
    public boolean canUsePortal(boolean allowPassengers) { return false; }

    @Override
    protected boolean canHitEntity(Entity target) {
        return !(target instanceof ImaginaryEnergyProjectile) && super.canHitEntity(target);
    }

    @Override
    public void tick() {
        if (waypoints.isEmpty()) {
            Vec3 start = position();
            super.tick();
            trail(start);
        } else {
            tickPath();
        }
        if (isRemoved()) return;
        if (!level().isClientSide()) {
            flightTicks++;
            if (remainingEnergy() <= strength) finish(position(), null, strength, null);
        }
    }

    private void tickPath() {
        double speed = getDeltaMovement().length();
        Vec3 start = position();
        Vec3 step = nextStep(waypoints, start, speed, getDeltaMovement().normalize());
        setDeltaMovement(step);
        super.tick();
        if (isRemoved() || pathDeflected) return;
        trail(start);
        double length = step.length();
        if (length < 1e-8) return;
        double nextSpeed = speed * getDeltaMovement().length() / length;
        Vec3 direction = step.scale(1 / length);
        if (nextSpeed < 1e-8) return;
        double remaining = speed - length;
        while (remaining > 1e-7) {
            start = position();
            step = nextStep(waypoints, start, remaining, direction);
            double stepLength = step.length();
            if (stepLength < 1e-8) break;
            setDeltaMovement(step);
            var hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS && !EventHooks.onProjectileImpact(this, hit)) {
                hitTargetOrDeflectSelf(hit);
                if (isRemoved()) return;
            }
            checkInsideBlocks();
            setPos(start.add(getDeltaMovement()));
            trail(start);
            if (pathDeflected) return;
            direction = step.scale(1 / stepLength);
            remaining -= stepLength;
        }
        setDeltaMovement(direction.scale(nextSpeed));
    }

    public static Vec3 nextStep(ArrayDeque<Vec3> waypoints, Vec3 position, double distance, Vec3 direction) {
        while (!waypoints.isEmpty()) {
            var delta = waypoints.element().subtract(position);
            double length = delta.length();
            if (length > distance) return delta.scale(distance / length);
            waypoints.remove();
            if (length > 1e-7) return delta;
        }
        return direction.scale(distance);
    }

    @Override
    protected void onDeflection(Entity deflector, boolean deflectedByPlayer) {
        super.onDeflection(deflector, deflectedByPlayer);
        if (boxScan != null && !boxScan.belongsTo(getOwner())) {
            boxScan.finish();
            boxScan = null;
        }
        if (!waypoints.isEmpty()) level().broadcastEntityEvent(this, END_PATH);
        pathDeflected = true;
        waypoints.clear();
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == END_PATH) waypoints.clear();
        else super.handleEntityEvent(event);
    }

    private void trail(Vec3 start) {
        if (!level().isClientSide() || isRemoved()) return;
        Vec3 camera = net.luoshu.srps.neoforge.client.BoxLandingGrid.firstPersonScanCamera(getOwner());
        Vec3 step = position().subtract(start);
        int count = Math.max(1, (int) Math.ceil(step.length() / 0.2));
        for (int i = 0; i < count; i++) {
            Vec3 point = start.add(step.scale((double) i / count));
            if (camera != null && (i > 0 || point.distanceToSqr(camera) < 9)) continue;
            level().addParticle(ParticleTypes.END_ROD, point.x, point.y, point.z, 0, 0, 0);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        finish(hit.getLocation(), hit.getEntity(), remainingEnergy(), null);
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        finish(hit.getLocation(), null, remainingEnergy(), hit);
    }

    private void finish(Vec3 position, Entity target, double energy, BlockHitResult blockHit) {
        if (!(level() instanceof ServerLevel server) || finished || isRemoved()) return;
        finished = true;
        try {
            ImaginaryEnergyRelease.onProjectileFinished(this, position, target, energy, blockHit);
        } finally {
            if (boxScan != null) boxScan.finish();
            discard();
            server.sendParticles(ParticleTypes.END_ROD, position.x, position.y, position.z, 6, 0.08, 0.08, 0.08, 0.02);
        }
    }
}
