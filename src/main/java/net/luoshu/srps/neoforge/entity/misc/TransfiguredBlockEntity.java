package net.luoshu.srps.neoforge.entity.misc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// 同步幻化外观并以组合整体处理碰撞与客户端插值。
public final class TransfiguredBlockEntity extends Entity {
    private static final EntityDataAccessor<BlockState> BLOCK_STATE=SynchedEntityData.defineId(TransfiguredBlockEntity.class,EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<CompoundTag> APPEARANCE=SynchedEntityData.defineId(TransfiguredBlockEntity.class,EntityDataSerializers.COMPOUND_TAG);
    public CompoundTag blockData;
    public int time;
    private BlockState partnerState;
    private BlockPos partnerOffset=BlockPos.ZERO;
    private boolean follower;
    private boolean solid;
    private AABB localBounds;
    private Vec3 lerpTarget;
    private int lerpSteps;
    public TransfiguredBlockEntity(EntityType<? extends TransfiguredBlockEntity> type,Level level) {super(type,level);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BLOCK_STATE,Blocks.SAND.defaultBlockState());builder.define(APPEARANCE,new CompoundTag());
    }
    public BlockState getBlockState() {return entityData.get(BLOCK_STATE);}
    public void initialize(BlockState state,BlockPos pos) {
        setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);entityData.set(BLOCK_STATE,state,true);
    }
    public CompoundTag appearance() {return entityData.get(APPEARANCE);}
    public void appearance(CompoundTag tag) {entityData.set(APPEARANCE,tag.copy(),true);}
    public boolean follower() {return follower;}
    public BlockState partnerState() {return partnerState;}
    public BlockPos partnerOffset() {return partnerOffset;}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if(APPEARANCE.equals(accessor) || BLOCK_STATE.equals(accessor))refreshBounds();
    }
    private AABB bounds(BlockState state,BlockPos offset) {
        var shape=state.getCollisionShape(level(),blockPosition().offset(offset));
        var box=shape.isEmpty()?new AABB(.01,0,.01,.99,.98,.99):shape.bounds();
        return box.move(offset.getX()-.5,offset.getY(),offset.getZ()-.5);
    }
    private void refreshBounds() {
        follower=appearance().getBoolean("follower");
        partnerState=appearance().contains("state")?NbtUtils.readBlockState(level().holderLookup(Registries.BLOCK),appearance().getCompound("state")):null;
        partnerOffset=BlockPos.of(appearance().getLong("offset"));
        solid=!getBlockState().getCollisionShape(level(),blockPosition()).isEmpty();
        localBounds=bounds(getBlockState(),BlockPos.ZERO);
        if(partnerState!=null)localBounds=localBounds.minmax(bounds(partnerState,partnerOffset));
        blocksBuilding=!follower();setBoundingBox(makeBoundingBox());
    }
    @Override protected AABB makeBoundingBox() {return localBounds==null?super.makeBoundingBox():localBounds.move(position());}
    @Override public boolean canBeCollidedWith() {
        return isAlive() && !follower && solid;
    }
    @Override public boolean isAttackable() {return false;}
    @Override public boolean isPickable() {return isAlive();}
    @Override public boolean displayFireAnimation() {return false;}
    @Override public boolean onlyOpCanSetNbt() {return true;}
    @Override protected MovementEmission getMovementEmission() {return MovementEmission.NONE;}
    @Override protected net.minecraft.network.chat.Component getTypeName() {
        return net.minecraft.network.chat.Component.translatable("entity.minecraft.falling_block_type",getBlockState().getBlock().getName());
    }
    @Override public void lerpTo(double x,double y,double z,float yRot,float xRot,int steps) {
        lerpTarget=new Vec3(x,y,z);lerpSteps=Math.max(1,steps);setRot(yRot,xRot);
    }
    @Override public void recreateFromPacket(net.minecraft.network.protocol.game.ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);refreshBounds();
    }
    @Override public void tick() {
        if(!level().isClientSide) {net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks.tick(this);return;}
        baseTick();
        if(lerpSteps>0) {setPos(position().lerp(lerpTarget,1.0/lerpSteps));lerpSteps--;}
    }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("BlockState",NbtUtils.writeBlockState(getBlockState()));tag.putInt("Time",time);
        tag.putBoolean("DropItem",false);tag.putBoolean("HurtEntities",false);
        if(blockData!=null)tag.put("TileEntityData",blockData.copy());
        tag.put("Appearance",appearance().copy());
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        var state=NbtUtils.readBlockState(level().holderLookup(Registries.BLOCK),tag.getCompound("BlockState"));
        entityData.set(BLOCK_STATE,state.isAir()?Blocks.SAND.defaultBlockState():state);
        time=tag.getInt("Time");blockData=tag.contains("TileEntityData")?tag.getCompound("TileEntityData").copy():null;
        appearance(tag.getCompound("Appearance"));
    }
}
