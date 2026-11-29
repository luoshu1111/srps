package net.luoshu.srps.neoforge.entity.misc;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityEffects;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityExecution;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.EventHooks;
import org.joml.Vector3f;

public final class HuntArrow extends Projectile {
    private static final EntityDataAccessor<Vector3f> TURN_TARGET =
        SynchedEntityData.defineId(HuntArrow.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(HuntArrow.class, EntityDataSerializers.BYTE);
    private static final byte FLYING = 0, FALLING = 1, RESTING = 2;
    private static final int LIFETIME = 100, BASE_RELAUNCHES = 3;
    private final long lifetime;
    private long remainingLife;
    private IntOpenHashSet pierced;
    private int relaunches;
    private BlockPos support;
    private BlockState supportState;
    private static final double TURN_COS = Math.cos(Math.toRadians(30));
    private static final double TURN_SIN = .5;
    private static final ResourceKey<DamageType> DAMAGE =
        ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.parse("srps:hunt_arrow"));

    public HuntArrow(EntityType<? extends HuntArrow> type, Level level) {
        this(type, level, 0);
    }

    public HuntArrow(EntityType<? extends HuntArrow> type, Level level, long extraTicks) {
        super(type, level);
        lifetime = LIFETIME + Math.clamp(extraTicks, 0L, Long.MAX_VALUE - LIFETIME);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(TURN_TARGET, new Vector3f());
        builder.define(PHASE, FLYING);
    }

    public boolean canRedirect(ServerPlayer user) {
        return isAlive() && (entityData.get(PHASE) == FLYING || relaunches < BASE_RELAUNCHES
            || relaunches < BASE_RELAUNCHES + PathAccessory.RETURNING_ARROWHEAD.get().equippedStrength(user));
    }

    public void redirect(ServerPlayer user, Vec3 velocity) {
        if (!canRedirect(user) || velocity.lengthSqr() == 0) return;
        boolean relaunch = entityData.get(PHASE) != FLYING;
        if (relaunch) {
            relaunches++;
            remainingLife = 0;
            if (pierced != null) pierced.clear();
            support = null;
            supportState = null;
            setOwner(user);
            entityData.set(PHASE, FLYING);
        }
        Vec3 forward = relaunch ? Vec3.ZERO : getLookAngle();
        Vec3 goal = velocity.normalize();
        boolean turn = forward.lengthSqr() > 0 && goal.lengthSqr() > 0 && forward.dot(goal) < .999999;
        entityData.set(TURN_TARGET, turn ? goal.toVector3f() : new Vector3f());
        setDeltaMovement(turn ? forward.scale(velocity.length()) : velocity);
        hurtMarked = true;
    }

    private void steer(Vector3f target) {
        Vec3 goal = new Vec3(target).normalize();
        Vec3 velocity = getDeltaMovement();
        Vec3 forward = velocity.normalize();
        double dot = forward.dot(goal);
        if (dot >= TURN_COS || forward.lengthSqr() == 0) {
            setDeltaMovement(goal.scale(velocity.length()));
            entityData.set(TURN_TARGET, new Vector3f());
            return;
        }
        Vec3 tangent = goal.subtract(forward.scale(dot));
        if (tangent.lengthSqr() < 1e-10) {
            tangent = forward.cross(Math.abs(forward.y) < .9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0));
        }
        Vec3 next = forward.scale(TURN_COS).add(tangent.normalize().scale(TURN_SIN));
        setDeltaMovement(next.scale(velocity.length()));
    }

    @Override protected void updateRotation() {
        Vec3 motion = getDeltaMovement();
        if (motion.lengthSqr() < 1e-12) return;
        if (motion.horizontalDistanceSqr() > 1e-12) setYRot((float)(Mth.atan2(motion.x, motion.z) * Mth.RAD_TO_DEG));
        setXRot((float)(Mth.atan2(motion.y, motion.horizontalDistance()) * Mth.RAD_TO_DEG));
    }

    @Override public Vec3 getLookAngle() {
        if (entityData.get(PHASE) == RESTING) return Vec3.directionFromRotation(-getXRot(), -getYRot());
        return getDeltaMovement().normalize();
    }

    @Override public boolean shouldRenderAtSqrDistance(double distance) {
        double range = 64 * getViewScale();
        return distance < range * range;
    }

    @Override public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        setDeltaMovement(packet.getXa(), packet.getYa(), packet.getZa());
        xRotO = getXRot();
        yRotO = getYRot();
    }

    @Override protected boolean canHitEntity(Entity target) {
        return !(target instanceof HuntArrow) && (pierced == null || !pierced.contains(target.getId())) && super.canHitEntity(target)
            && getOwner() instanceof ServerPlayer player && PathAbilityExecution.canHarmEntity(player, target);
    }

    @Override protected void onHitEntity(EntityHitResult hit) {
        if (getOwner() instanceof ServerPlayer player) {
            var source = damageSources().source(DAMAGE, this, player);
            var base = getType().getDimensions();
            double widthRatio = getBbWidth() / (double) base.width();
            double heightRatio = getBbHeight() / (double) base.height();
            float damage = (float) Math.max(1, widthRatio * widthRatio * heightRatio);
            PathAbilityEffects.secondary(() -> hit.getEntity().hurt(source, damage));
        }
    }

    @Override protected double getDefaultGravity() { return .03; }

    private void startCountdown() {
        if (remainingLife == 0) remainingLife = lifetime;
    }

    private boolean pierceEntities(Vec3 start, Vec3 end, AABB sweep) {
        var targets = level().getEntities(this, sweep, this::canHitEntity);
        if (targets.isEmpty()) return false;
        var hits = new ArrayList<EntityHitResult>();
        for (var target : targets) {
            var bounds = target.getBoundingBox().inflate(target.getPickRadius());
            var contact = bounds.contains(start) ? start : bounds.clip(start, end).orElse(null);
            if (contact != null) hits.add(new EntityHitResult(target, contact));
        }
        hits.sort(Comparator.comparingDouble(hit -> start.distanceToSqr(hit.getLocation())));
        for (var hit : hits) {
            if (!hit.getEntity().isAlive() || EventHooks.onProjectileImpact(this, hit)) continue;
            startCountdown();
            if (hitTargetOrDeflectSelf(hit) != ProjectileDeflection.NONE) return true;
            if (pierced == null) pierced = new IntOpenHashSet();
            pierced.add(hit.getEntity().getId());
        }
        return false;
    }

    private void stopAt(HitResult hit) {
        updateRotation();
        setPos(hit.getLocation());
        byte phase = FALLING;
        if (hit instanceof BlockHitResult block) {
            var face = block.getDirection();
            setPos(position().add(Vec3.atLowerCornerOf(face.getNormal()).scale(.04)));
            if (face == Direction.UP) {
                phase = RESTING;
                support = block.getBlockPos().immutable();
                supportState = level().getBlockState(support);
                setXRot(0);
            }
        }
        entityData.set(PHASE, phase);
        entityData.set(TURN_TARGET, new Vector3f());
        setDeltaMovement(Vec3.ZERO);
        hurtMarked = true;
    }

    private boolean stoppedOnImpact(byte phase, boolean phasing, BlockHitResult block, Vec3 start, Vec3 motion) {
        HitResult hit = block;
        if (phase == FLYING) {
            var sweep = getBoundingBox().expandTowards(motion).inflate(.3);
            if (phasing) {
                if (pierceEntities(start, block.getLocation(), sweep)) return false;
            } else {
                var entity = ProjectileUtil.getEntityHitResult(this, start, block.getLocation(), sweep,
                    this::canHitEntity, start.distanceToSqr(block.getLocation()));
                if (entity != null) hit = entity;
            }
        }
        if (hit.getType() == HitResult.Type.MISS) return false;
        if (phase == FLYING && EventHooks.onProjectileImpact(this, hit)) return false;
        startCountdown();
        if (phase == FLYING && hitTargetOrDeflectSelf(hit) != ProjectileDeflection.NONE) return false;
        stopAt(hit);
        return true;
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide() && remainingLife > 0 && --remainingLife == 0) {
            discard();
            return;
        }
        byte phase = entityData.get(PHASE);
        boolean phasing = !level().isClientSide() && PhasingEntities.active(this);
        if (phase == RESTING) {
            if (level().isClientSide() || level().getBlockState(support) == supportState
                && (!phasing || PhasingEntities.blocksPhasing(supportState, level(), support))) return;
            phase = FALLING;
            entityData.set(PHASE, phase);
        }
        var target = entityData.get(TURN_TARGET);
        if (target.lengthSquared() > 0) steer(target);
        Vec3 start = position();
        Vec3 motion = getDeltaMovement();
        Vec3 end = start.add(motion);
        if (!level().isClientSide()) {
            var block = level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this) {
                @Override public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
                    return phasing && !PhasingEntities.blocksPhasing(state, level, pos)
                        ? Shapes.empty() : super.getBlockShape(state, level, pos);
                }
            });
            if (stoppedOnImpact(phase, phasing, block, start, motion)) return;
            if (motion != getDeltaMovement()) end = start.add(getDeltaMovement());
        }
        updateRotation();
        setPos(end);
        checkInsideBlocks();
        setDeltaMovement(getDeltaMovement().scale(isInWater() ? .8 : .99));
        applyGravity();
    }
}
