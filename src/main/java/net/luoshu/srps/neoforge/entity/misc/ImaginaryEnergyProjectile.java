package net.luoshu.srps.neoforge.entity.misc;

import net.luoshu.srps.neoforge.system.skill.EnergyProjectileEffect;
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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import java.util.function.Predicate;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import net.neoforged.neoforge.event.EventHooks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

public final class ImaginaryEnergyProjectile extends Projectile implements IEntityWithComplexSpawn {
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
    private int beamArgb = EnergyReleaseSettings.DEFAULT_BEAM_ARGB;
    private int beamBurst;
    private int previousTurnCount;
    private double initialEnergy = EnergyReleaseSettings.DEFAULT.energy();
    private double strength = EnergyReleaseSettings.DEFAULT.strength();
    private int flightTicks;
    private List<Vec3> collisionOffsets = List.of(Vec3.ZERO);
    private boolean finished;
    private BoxScan boxScan;
    private EnergyProjectileEffect pendingEffect;
    private double pendingTrailRadius;

    public void startEnergyEffect(EnergyProjectileEffect effect, double radius) {
        pendingEffect = effect;
        pendingTrailRadius = radius;
    }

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

    public void setCollisionOffsets(List<Vec3> offsets) { collisionOffsets = offsets; }

    public double remainingEnergy() {
        return EnergyReleaseSettings.remainingEnergy(initialEnergy, strength, flightTicks);
    }

    public void follow(Collection<Vec3> points) {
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
            buffer.writeInt(beamArgb);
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
            beamArgb = buffer.readInt();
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
        beamArgb = settings.beamArgb();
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
    public int beamArgb() { return beamArgb; }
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
        if (finished || isRemoved()) return;
        if (pendingEffect != null) {
            pendingEffect.startOnProjectile(this, pendingTrailRadius);
            pendingEffect = null;
        }
        super.tick();
        previousTurnCount = beamTurns.size();
        double speed = getDeltaMovement().length();
        double remaining = speed;
        Vec3 direction = getDeltaMovement().normalize();
        boolean water = isInWater();
        do {
            int pending = waypoints.size();
            Vec3 step = nextStep(waypoints, position(), remaining, direction);
            setDeltaMovement(step);
            var hit = firstContact(level(), this, position(), position().add(step), collisionOffsets, beamRadius, this::canHitEntity);
            if (hit != null && !EventHooks.onProjectileImpact(this, hit))
                hitTargetOrDeflectSelf(hit);
            if (isRemoved()) return;
            checkInsideBlocks();
            Vec3 movement = getDeltaMovement();
            updateRotation();
            setPos(position().add(movement));
            if (!beamTurns.isEmpty() && pending != waypoints.size()) addBeamTurn(position());
            if (!movement.equals(step)) {
                speed = movement.length();
                direction = movement.normalize();
                break;
            }
            double length = step.length();
            if (length < 1e-8) break;
            direction = step.scale(1 / length);
            remaining -= length;
        } while (remaining > 1e-7);
        Vec3 velocity = direction.scale(speed);
        if (water) {
            Vec3 tail = position().subtract(velocity.scale(0.25));
            for (int i = 0; i < 4; i++) level().addParticle(net.minecraft.core.particles.ParticleTypes.BUBBLE,
                tail.x, tail.y, tail.z, velocity.x, velocity.y, velocity.z);
        }
        setDeltaMovement(velocity.scale(water ? 0.8F : 0.99F));
        applyGravity();
        if (!level().isClientSide()) {
            flightTicks++;
            if (remainingEnergy() <= strength) finish(position(), null, strength, null);
        }
    }

    public static HitResult firstContact(Level level, Entity source, Vec3 start, Vec3 end, List<Vec3> offsets,
                                         double radius, Predicate<Entity> canHit) {
        if (offsets.size() == 1) {
            var block = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source));
            var entity = ProjectileUtil.getEntityHitResult(level, source, start, block.getLocation(),
                new AABB(start, end).inflate(1), canHit);
            if (entity != null) return entity;
            return block.getType() == HitResult.Type.MISS ? null : block;
        }
        var bounds = new AABB(start, end).inflate(radius + 1);
        var candidates = level.getEntities(source, bounds, canHit);
        if (candidates.isEmpty() && airSections(level, bounds)) return null;
        HitResult closest = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (Vec3 offset : offsets) {
            Vec3 from = start.add(offset), to = end.add(offset);
            var block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source));
            if (block.getType() != HitResult.Type.MISS) {
                double distance = from.distanceToSqr(block.getLocation());
                if (distance < nearest || (distance == nearest && closest instanceof EntityHitResult)) {
                    nearest = distance;
                    closest = block;
                }
            }
            for (var entity : candidates) {
                var box = entity.getBoundingBox();
                var padded = box.inflate(0.3);
                Vec3 contact = padded.contains(from) ? from : padded.clip(from, block.getLocation()).orElse(null);
                if (contact == null) continue;
                double distance = from.distanceToSqr(contact);
                if (distance >= nearest) continue;
                nearest = distance;
                Vec3 point = box.contains(from) ? from : box.clip(from, block.getLocation()).orElseGet(() ->
                    new Vec3(Math.clamp(contact.x, box.minX, box.maxX), Math.clamp(contact.y, box.minY, box.maxY),
                        Math.clamp(contact.z, box.minZ, box.maxZ)));
                closest = new EntityHitResult(entity, point);
            }
        }
        return closest;
    }

    private static boolean airSections(Level level, AABB bounds) {
        int bottom = Mth.floor(bounds.minY) & ~15;
        int top = Mth.floor(bounds.maxY);
        int lastX = Mth.floor(bounds.maxX) >> 4, lastZ = Mth.floor(bounds.maxZ) >> 4;
        for (int x = Mth.floor(bounds.minX) >> 4; x <= lastX; x++) {
            for (int z = Mth.floor(bounds.minZ) >> 4; z <= lastZ; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null || !chunk.isYSpaceEmpty(bottom, top)) return false;
            }
        }
        return true;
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
