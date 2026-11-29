package net.luoshu.srps.neoforge.entity.misc;

import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import java.util.Set;
import net.luoshu.srps.neoforge.block.AmberCrystalBlock;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.luoshu.srps.neoforge.system.path.elation.EntityResize;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;

public final class TransfiguredBlockEntity extends Entity {
    private static final EntityDataAccessor<BlockState> BLOCK_STATE=SynchedEntityData.defineId(TransfiguredBlockEntity.class,EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<CompoundTag> APPEARANCE=SynchedEntityData.defineId(TransfiguredBlockEntity.class,EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Float> RESIZE_SCALE=SynchedEntityData.defineId(TransfiguredBlockEntity.class,EntityDataSerializers.FLOAT);
    private static final Set<Class<?>> INERT_FLOORS=Set.of(Block.class,GrassBlock.class,SnowyDirtBlock.class,MyceliumBlock.class,
        RotatedPillarBlock.class,DropExperienceBlock.class,ColoredFallingBlock.class,LeavesBlock.class,AmberCrystalBlock.class);
    public long terrainExpiryCheck=Long.MIN_VALUE;
    @Override public void onAddedToLevel() {
        super.onAddedToLevel();
        TransfiguredBlocks.trackExpiry(this);
    }
    @Override public void onRemovedFromLevel() {
        TransfiguredBlocks.forgetExpiry(this);
        super.onRemovedFromLevel();
    }

    public CompoundTag blockData;
    public int time;
    private BlockState partnerState;
    private BlockPos partnerOffset=BlockPos.ZERO;
    private boolean follower;
    private boolean solid;
    private AABB localBounds;
    private Vec3 lerpTarget;
    private int lerpSteps;
    private TransfiguredBlockEntity support;
    private long restoredAt=Long.MIN_VALUE;

    public void restoredAt(long gameTime) {restoredAt=gameTime;}
    public boolean resumedThisTick(long gameTime) {return restoredAt==gameTime;}

    public void clearSupport() {support=null;}
    public TransfiguredBlockEntity entitySupport() {return support;}
    void noteSupport(TransfiguredBlockEntity candidate,AABB bounds) {
        var box=getBoundingBox();
        if(bounds.maxY==box.minY && bounds.minX<box.maxX && bounds.maxX>box.minX
            && bounds.minZ<box.maxZ && bounds.maxZ>box.minZ)support=candidate;
    }

    public boolean restingOnSupport() {
        if(!onGround() || isNoGravity() || noPhysics || getDeltaMovement().lengthSqr()!=0 || isOnFire()
            || fallDistance!=0 || wasInPowderSnow || isInPowderSnow || PhasingEntities.active(this))return false;
        var pos=blockPosition();
        var box=getBoundingBox();
        if(box.minY!=pos.getY() || box.maxY>pos.getY()+1 || box.minX<pos.getX() || box.maxX>pos.getX()+1
            || box.minZ<pos.getZ() || box.maxZ>pos.getZ()+1 || !level().getBlockState(pos).is(Blocks.AIR))return false;
        var below=pos.below();var state=level().getBlockState(below);
        if(inertSupport(state,level(),below)) {support=null;return true;}
        if(!state.is(Blocks.AIR) || support==null || !support.isAlive() || !support.isAddedToLevel()
            || support.level()!=level() || !canCollideWith(support))return false;
        var base=support.getBoundingBox();
        return base.maxY==box.minY && base.minX<box.maxX && base.maxX>box.minX && base.minZ<box.maxZ && base.maxZ>box.minZ;
    }
    public static boolean inertSupport(BlockState state,BlockGetter level,BlockPos pos) {
        return (INERT_FLOORS.contains(state.getBlock().getClass())
            || state.is(SrpsBlocks.SETTLED_AMBER.get())) && state.isCollisionShapeFullBlock(level,pos);
    }
    public TransfiguredBlockEntity(EntityType<? extends TransfiguredBlockEntity> type,Level level) {super(type,level);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BLOCK_STATE,Blocks.SAND.defaultBlockState());builder.define(APPEARANCE,new CompoundTag());
        builder.define(RESIZE_SCALE,1F);
    }
    public BlockState getBlockState() {return entityData.get(BLOCK_STATE);}
    public void initialize(BlockState state,BlockPos pos) {
        setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);entityData.set(BLOCK_STATE,state,true);
    }
    public CompoundTag appearance() {return entityData.get(APPEARANCE);}
    public void appearance(CompoundTag tag) {entityData.set(APPEARANCE,tag.copy(),true);}
    public boolean follower() {return follower;}
    public float resizeScale() {return entityData.get(RESIZE_SCALE);}
    public void setResizeScale(float scale) {entityData.set(RESIZE_SCALE,scale);}
    public BlockState partnerState() {return partnerState;}
    public BlockPos partnerOffset() {return partnerOffset;}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if(APPEARANCE.equals(accessor) || BLOCK_STATE.equals(accessor))refreshBounds();
        if(RESIZE_SCALE.equals(accessor))refreshDimensions();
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
    @Override protected AABB makeBoundingBox() {
        return localBounds==null?super.makeBoundingBox():EntityResize.scaleBounds(this,localBounds.move(position()),resizeScale());
    }
    @Override public boolean canBeCollidedWith() {
        return isAlive() && !follower && solid;
    }
    @Override public boolean isAttackable() {return false;}
    @Override public boolean isPickable() {return isAlive();}
    @Override public boolean displayFireAnimation() {return false;}
    @Override public boolean onlyOpCanSetNbt() {return true;}
    @Override protected MovementEmission getMovementEmission() {return MovementEmission.NONE;}
    @Override protected Component getTypeName() {
        return Component.translatable("entity.minecraft.falling_block_type",getBlockState().getBlock().getName());
    }
    @Override public void lerpTo(double x,double y,double z,float yRot,float xRot,int steps) {
        lerpTarget=new Vec3(x,y,z);lerpSteps=Math.max(1,steps);setRot(yRot,xRot);
    }
    @Override public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);refreshBounds();
    }
    @Override public void updateFluidHeightAndDoFluidPushing() {
        if(!level().isClientSide() || SectionContents.mayContain(level(),getBoundingBox(),0,state -> !state.getFluidState().isEmpty()))
            super.updateFluidHeightAndDoFluidPushing();
    }
    @Override public void tick() {
        if(!level().isClientSide) {TransfiguredBlocks.tick(this);return;}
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
