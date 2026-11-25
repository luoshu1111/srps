package net.luoshu.srps.neoforge.entity.misc;

import net.luoshu.srps.neoforge.system.skill.BoxScan;
import net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyRelease;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Collections;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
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
    private static final float MAX_BEAM_WIDTH = 5F;
    private static final byte END_PATH = 61;
    private static final EntityDataAccessor<Float> CUBE_WIDTH =
        SynchedEntityData.defineId(ImaginaryEnergyProjectile.class, EntityDataSerializers.FLOAT);
    private final ArrayDeque<Vec3> waypoints = new ArrayDeque<>();
    private final List<Vec3> beamTurns = new ArrayList<>();
    private final List<Vec3> beamView = Collections.unmodifiableList(beamTurns);
    private AABB beamBounds;
    private Vec3 muzzleOffset = Vec3.ZERO;
    private Vec3 viewOffset = Vec3.ZERO;
    private boolean curvedBeam;
    private float beamRadius;
    private int beamBurst;
    private int previousTurnCount;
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
        if (!waypoints.isEmpty() || !beamTurns.isEmpty()) super.sendPairingData(player, packets);
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        buffer.writeCollection(waypoints, FriendlyByteBuf::writeVec3);
        if (!waypoints.isEmpty()) buffer.writeVec3(getDeltaMovement());
        buffer.writeCollection(beamTurns, FriendlyByteBuf::writeVec3);
        if (!beamTurns.isEmpty()) {
            buffer.writeVec3(muzzleOffset);
            buffer.writeVec3(viewOffset);
            buffer.writeBoolean(curvedBeam);
            buffer.writeFloat(beamRadius);
            buffer.writeVarInt(beamBurst);
        }
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        waypoints.clear();
        waypoints.addAll(buffer.readCollection(FriendlyByteBuf.limitValue(ArrayList::new, buffer.readableBytes() / (3 * Double.BYTES)), FriendlyByteBuf::readVec3));
        if (!waypoints.isEmpty()) setDeltaMovement(buffer.readVec3());
        beamTurns.clear();
        beamBounds = null;
        buffer.readCollection(FriendlyByteBuf.limitValue(ArrayList::new, buffer.readableBytes() / (3 * Double.BYTES)),
            FriendlyByteBuf::readVec3).forEach(this::addBeamTurn);
        if (!beamTurns.isEmpty()) {
            muzzleOffset = buffer.readVec3();
            viewOffset = buffer.readVec3();
            curvedBeam = buffer.readBoolean();
            beamRadius = buffer.readFloat();
            beamBurst = buffer.readVarInt();
        }
        previousTurnCount = beamTurns.size();
    }

    public ImaginaryEnergyProjectile(EntityType<? extends ImaginaryEnergyProjectile> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(CUBE_WIDTH, 0F);
    }

    public void showReleaseCube(EnergyReleaseSettings settings, int burst) {
        float coreWidth = getBbWidth() + (float) (0.01 * settings.energy() + 0.02 * settings.strength());
        beamRadius = (float) settings.radius();
        curvedBeam = settings.curvedBeam();
        float width = Math.min(MAX_BEAM_WIDTH, coreWidth + beamRadius);
        entityData.set(CUBE_WIDTH, width);
        addBeamTurn(position());
        previousTurnCount = 1;
        if (settings.path().points().isEmpty() && settings.frame() == EnergyReleaseSettings.Frame.VIEW) beamBurst = burst;
        if (getOwner() instanceof ServerPlayer player) {
            double side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
            muzzleOffset = Vec3.directionFromRotation(0, player.getYRot() + 90).scale(side * 0.65)
                .add(player.getLookAngle().scale(0.65)).add(0, -0.40, 0);
            viewOffset = position().vectorTo(player.getEyePosition()).add(player.getLookAngle().scale(0.45));
        }
    }

    public List<Vec3> beamTurns() { return beamView; }
    public int previousTurnCount() { return previousTurnCount; }
    public Vec3 muzzleOffset() { return muzzleOffset; }
    public Vec3 viewOffset() { return viewOffset; }
    public boolean curvedBeam() { return curvedBeam; }
    public float beamRadius() { return beamRadius; }
    public int beamBurst() { return beamBurst; }
    public AABB beamBounds() { return beamBounds; }

    private void addBeamTurn(Vec3 pos) {
        if (!beamTurns.isEmpty() && beamTurns.getLast().distanceToSqr(pos) < 1e-12) return;
        beamTurns.add(pos);
        beamBounds = beamBounds == null ? new AABB(pos, pos) : beamBounds.minmax(new AABB(pos, pos));
    }

    public float cubeWidth() {
        return entityData.get(CUBE_WIDTH);
    }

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
        previousTurnCount = beamTurns.size();
        if (waypoints.isEmpty()) {
            super.tick();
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
        int pending = waypoints.size();
        Vec3 step = nextStep(waypoints, start, speed, getDeltaMovement().normalize());
        setDeltaMovement(step);
        super.tick();
        if (isRemoved() || pathDeflected) return;
        if (!beamTurns.isEmpty() && pending != waypoints.size()) addBeamTurn(position());
        double length = step.length();
        if (length < 1e-8) return;
        double nextSpeed = speed * getDeltaMovement().length() / length;
        Vec3 direction = step.scale(1 / length);
        if (nextSpeed < 1e-8) return;
        double remaining = speed - length;
        while (remaining > 1e-7) {
            start = position();
            pending = waypoints.size();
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
            if (pathDeflected) return;
            if (!beamTurns.isEmpty() && pending != waypoints.size()) addBeamTurn(position());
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
        beamBurst = 0;
        if (!beamTurns.isEmpty()) addBeamTurn(position());
        if (boxScan != null && !boxScan.belongsTo(getOwner())) {
            boxScan.finish();
            boxScan = null;
        }
        if (!waypoints.isEmpty() || !beamTurns.isEmpty()) level().broadcastEntityEvent(this, END_PATH);
        pathDeflected = true;
        waypoints.clear();
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == END_PATH) {
            beamBurst = 0;
            if (!beamTurns.isEmpty()) addBeamTurn(position());
            waypoints.clear();
        } else super.handleEntityEvent(event);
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
        if (!(level() instanceof ServerLevel) || finished || isRemoved()) return;
        finished = true;
        try {
            ImaginaryEnergyRelease.onProjectileFinished(this, position, target, energy, blockHit);
        } finally {
            if (boxScan != null) boxScan.finish();
            discard();
        }
    }
}
