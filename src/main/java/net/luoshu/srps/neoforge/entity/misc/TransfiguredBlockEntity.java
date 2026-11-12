package net.luoshu.srps.neoforge.entity.misc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// 同步幻化外观并以组合整体处理碰撞与客户端插值。
public final class TransfiguredBlockEntity extends FallingBlockEntity {
    private static final EntityDataAccessor<CompoundTag> APPEARANCE=SynchedEntityData.defineId(TransfiguredBlockEntity.class,EntityDataSerializers.COMPOUND_TAG);
    private AABB localBounds;
    private Vec3 lerpTarget;
    private int lerpSteps;
    public TransfiguredBlockEntity(EntityType<? extends FallingBlockEntity> type,Level level) {super(type,level);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);builder.define(APPEARANCE,new CompoundTag());
    }
    public CompoundTag appearance() {return entityData.get(APPEARANCE);}
    public void appearance(CompoundTag tag) {entityData.set(APPEARANCE,tag.copy());refreshBounds();}
    public boolean follower() {return appearance().getBoolean("follower");}
    public BlockState partnerState() {return NbtUtils.readBlockState(level().holderLookup(Registries.BLOCK),appearance().getCompound("state"));}
    public BlockPos partnerOffset() {return BlockPos.of(appearance().getLong("offset"));}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if(APPEARANCE.equals(accessor))refreshBounds();
    }
    private AABB bounds(BlockState state,BlockPos offset) {
        var shape=state.getCollisionShape(level(),blockPosition().offset(offset));
        var box=shape.isEmpty()?new AABB(.01,0,.01,.99,.98,.99):shape.bounds();
        return box.move(offset.getX()-.5,offset.getY(),offset.getZ()-.5);
    }
    private void refreshBounds() {
        localBounds=bounds(getBlockState(),BlockPos.ZERO);
        if(appearance().contains("state"))localBounds=localBounds.minmax(bounds(partnerState(),partnerOffset()));
        blocksBuilding=!follower();setBoundingBox(makeBoundingBox());
    }
    @Override protected AABB makeBoundingBox() {return localBounds==null?super.makeBoundingBox():localBounds.move(position());}
    @Override public boolean canBeCollidedWith() {
        return isAlive() && !follower() && !getBlockState().getCollisionShape(level(),blockPosition()).isEmpty();
    }
    @Override public void lerpTo(double x,double y,double z,float yRot,float xRot,int steps) {
        lerpTarget=new Vec3(x,y,z);lerpSteps=Math.max(1,steps);setRot(yRot,xRot);
    }
    @Override public void recreateFromPacket(net.minecraft.network.protocol.game.ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);refreshBounds();
    }
    @Override public void tick() {
        if(!level().isClientSide) {super.tick();return;}
        baseTick();
        if(lerpSteps>0) {setPos(position().lerp(lerpTarget,1.0/lerpSteps));lerpSteps--;}
    }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);tag.put("Appearance",appearance().copy());
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);appearance(tag.getCompound("Appearance"));
    }
}
