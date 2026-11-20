package net.luoshu.srps.neoforge.entity.misc;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.preservation.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.*;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class AmberCrystalEntity extends Entity {
    private static final EntityDataAccessor<CompoundTag> LAYOUT=SynchedEntityData.defineId(AmberCrystalEntity.class,EntityDataSerializers.COMPOUND_TAG);
    private Set<BlockPos> offsets=Set.of();
    private AABB localBounds;
    private AmberFormationIndex.Area indexedArea;
    private UUID owner;
    private String ownerName;
    private CompoundTag algorithm=new CompoundTag();
    private long expires;
    private int waves;
    private boolean retained,materializing;
    private PathAbilityExecution.Continuation continuation;
    private PathAbilityExecution.Frame growthFrame;

    public AmberCrystalEntity(EntityType<? extends AmberCrystalEntity> type,Level level) {
        super(type,level);
    }

    public static AmberCrystalEntity create(ServerPlayer player,Vec3 origin,PathShapeParameter shape,int requested,double seconds) {
        var level=player.serverLevel();
        var center=BlockPos.containing(origin);
        int count=Math.min(requested,AmberCrystals.capacity(PathData.getLevel(player,SrpsPaths.PRESERVATION)));
        long ticks=TransfiguredBlocks.durationTicks(seconds);
        if(count<=0 || ticks==0 || !AmberCrystals.valid(player,center))return null;
        var entity=new AmberCrystalEntity(SrpsEntities.AMBER_FORMATION.get(),level);
        entity.setPos(Vec3.atBottomCenterOf(center));
        entity.owner=player.getUUID();
        entity.ownerName=player.getGameProfile().getName();
        entity.expires=level.getGameTime()+Math.min(ticks,Long.MAX_VALUE-level.getGameTime());
        entity.algorithm=AmberCrystalGrowth.algorithm(entity.getUUID(),shape,count,0,BlockPos.ZERO);
        return entity.expand(player,0) && level.addFreshEntity(entity)?entity:null;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {builder.define(LAYOUT,new CompoundTag());}
    public Set<BlockPos> offsets() {return offsets;}
    public UUID owner() {return owner;}
    public long expires() {return expires;}
    public int layer() {return algorithm.getInt("layer");}
    public PathShapeParameter shape() {return AmberCrystalGrowth.shape(algorithm);}
    public boolean retained() {return retained;}
    public void retain() {retained=true;}

    private void layout(Collection<BlockPos> cells) {
        var tag=new CompoundTag();
        tag.putLongArray("cells",cells.stream().mapToLong(BlockPos::asLong).toArray());
        entityData.set(LAYOUT,tag);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(!LAYOUT.equals(key))return;
        var cells=new LinkedHashSet<BlockPos>();
        AABB bounds=null;
        for(long packed:entityData.get(LAYOUT).getLongArray("cells")) {
            var offset=BlockPos.of(packed);
            cells.add(offset);
            var box=new AABB(offset);
            bounds=bounds==null?box:bounds.minmax(box);
        }
        offsets=Collections.unmodifiableSet(cells);
        localBounds=bounds==null?null:bounds.move(-.5,0,-.5);
        setBoundingBox(makeBoundingBox());
        if(indexedArea!=null)index(new AmberFormationIndex.Area(getBoundingBox()));
    }

    @Override protected AABB makeBoundingBox() {return localBounds==null?super.makeBoundingBox():localBounds.move(position());}
    @Override public void setPos(double x,double y,double z) {
        super.setPos(x,y,z);
        if(indexedArea!=null)index(new AmberFormationIndex.Area(getBoundingBox()));
    }
    private void index(AmberFormationIndex.Area area) {
        level().getData(SrpsPathData.AMBER_FORMATIONS).update(this,indexedArea,area);
        indexedArea=area;
    }
    @Override public boolean onlyOpCanSetNbt() {return true;}
    @Override public boolean isPickable() {return isAlive();}
    @Override public void onAddedToLevel() {
        super.onAddedToLevel();
        index(new AmberFormationIndex.Area(getBoundingBox()));
    }
    @Override public void onRemovedFromLevel() {
        index(null);
        stopFollowing();
        super.onRemovedFromLevel();
    }

    public static List<AmberCrystalEntity> at(Level level,BlockPos pos) {
        if(!level.hasData(SrpsPathData.AMBER_FORMATIONS))return List.of();
        return level.getData(SrpsPathData.AMBER_FORMATIONS).at(pos).stream().filter(e -> e.isAlive()
            && e.offsets.contains(pos.subtract(e.blockPosition()))).toList();
    }

    public static List<VoxelShape> collisions(Level level,Entity moving,AABB box,List<VoxelShape> base) {
        if(!level.hasData(SrpsPathData.AMBER_FORMATIONS))return base;
        List<VoxelShape> result=base;
        for(var crystal:level.getData(SrpsPathData.AMBER_FORMATIONS).near(box)) {
            if(crystal==moving || !crystal.isAlive() || !crystal.getBoundingBox().intersects(box))continue;
            for(var offset:crystal.cellsIn(box)) {
                if(!crystal.offsets.contains(offset))continue;
                if(result==base)result=new ArrayList<>(base);
                result.add(Shapes.create(crystal.cellBox(offset)));
            }
        }
        return result;
    }

    private Iterable<BlockPos> cellsIn(AABB box) {
        var local=box.intersect(getBoundingBox()).move(.5-getX(),-getY(),.5-getZ());
        return BlockPos.betweenClosed(BlockPos.containing(local.minX,local.minY,local.minZ),
            BlockPos.containing(Math.nextDown(local.maxX),Math.nextDown(local.maxY),Math.nextDown(local.maxZ)));
    }

    public static AmberCrystalEntity enclosingEyes(LivingEntity living) {
        var level=living.level();
        if(living.noPhysics || !level.hasData(SrpsPathData.AMBER_FORMATIONS))return null;
        float width=living.getBbWidth()*.8F;
        var eyes=AABB.ofSize(living.getEyePosition(),width,1e-6,width);
        for(var crystal:level.getData(SrpsPathData.AMBER_FORMATIONS).near(eyes)) {
            if(!crystal.isAlive() || !crystal.getBoundingBox().intersects(eyes))continue;
            for(var offset:crystal.cellsIn(eyes))if(crystal.offsets.contains(offset))return crystal;
        }
        return null;
    }

    private AABB cellBox(BlockPos offset) {return new AABB(offset).move(getX()-.5,getY(),getZ()-.5);}

    private boolean expand(ServerPlayer player,int layer) {
        var cells=new ArrayList<BlockPos>();
        for(var offset:shape().offsets(algorithm.getInt("seed_count"),layer)) {
            var pos=blockPosition().offset(offset);
            if(!AmberCrystals.valid(player,pos) || !accessible(player,pos) || !level().isEmptyBlock(pos))continue;
            if(at(level(),pos).stream().anyMatch(other -> other!=this))continue;
            if(!level().getEntities(this,cellBox(offset),e -> e instanceof LivingEntity?layer==0:e.canBeCollidedWith()).isEmpty())continue;
            cells.add(offset);
        }
        if(cells.isEmpty())return false;
        layout(cells);
        algorithm.putInt("layer",layer);
        return true;
    }

    private static boolean accessible(ServerPlayer player,BlockPos pos) {
        var level=player.serverLevel();
        return !player.isSpectator() && player.mayBuild() && level.isInWorldBounds(pos) && level.hasChunkAt(pos)
            && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player,pos);
    }

    public PathAbilityExecution.Frame output(PathAbilityExecution.Frame input,ServerPlayer player) {
        return input.withBlock(null).withTargets(List.of(this)).withFilters(0)
            .withPosition(new PathPositionParameter(blockPosition().offset(offsets.iterator().next()).getCenter(),Optional.of(player))).withCrystals(List.of(getUUID()));
    }

    public PathAbilityExecution.Frame startGrowth(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input,int count) {
        if(!scheduleGrowth(context.player(),count))return null;
        growthFrame=output(input,context.player()).withGrowth(List.of(getUUID())).withDeadline(expires);
        continuation=context.continueAfter(node);
        return growthFrame;
    }

    public boolean scheduleGrowth(ServerPlayer player,int count) {
        if(count<1 || count>5 || !player.getUUID().equals(owner) || player.level()!=level()
            || !isAlive() || materializing || layer()!=0 || level().getGameTime()>=expires)return false;
        stopFollowing();
        waves=count;
        return true;
    }

    private void stopFollowing() {
        if(continuation!=null)continuation.close();
        continuation=null;
        growthFrame=null;
    }

    public void cancelGrowth() {
        waves=0;
        stopFollowing();
    }

    public void dissolve(BlockPos pos) {
        var remaining=new LinkedHashSet<>(offsets);
        if(!remaining.remove(pos.subtract(blockPosition())))return;
        cancelGrowth();
        if(remaining.isEmpty())discard();else layout(remaining);
    }

    @Override public void tick() {
        super.tick();
        if(!(level() instanceof ServerLevel level))return;
        if(owner==null || offsets.isEmpty()) {discard();return;}
        var player=level.getPlayerByUUID(owner) instanceof ServerPlayer p?p:null;
        if(materializing || level.getGameTime()>=expires || player==null || !player.isAlive()) {
            cancelGrowth();
            setDeltaMovement(Vec3.ZERO);
            if(!retained)discard();
            else if(!materializing || tickCount%20==0) {
                materializing=true;
                materialize(player!=null?player:FakePlayerFactory.get(level,new GameProfile(owner,ownerName)));
            }
            return;
        }
        var motion=getDeltaMovement();
        if(motion.lengthSqr()>1e-8) {
            var step=motion;
            for(var offset:offsets) {
                var box=cellBox(offset);
                var swept=box.expandTowards(step);
                step=PhasingEntities.active(this)?PhasingEntities.clipProtectedBlocks(this,box,step)
                    :Entity.collideBoundingBox(this,step,box,level,collisions(level,this,swept,level.getEntityCollisions(this,swept)));
                if(step.lengthSqr()<1e-8)break;
            }
            setPos(position().add(step));
            setDeltaMovement(step.scale(.98));
        }
        while(waves>0) {
            if(!expand(player,layer()+1))waves=0;
            else {
                waves--;
                if(continuation!=null)continuation.resume(output(growthFrame,player));
            }
            if(waves==0)stopFollowing();
            if(expires-level.getGameTime()>waves+1)break;
        }
    }

    private void materialize(ServerPlayer player) {
        var level=player.serverLevel();
        var state=SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState();
        var remaining=new ArrayList<BlockPos>();
        for(var offset:offsets) {
            var pos=blockPosition().offset(offset);
            if(!accessible(player,pos) || !level.isEmptyBlock(pos)) {remaining.add(offset);continue;}
            var event=new BlockEvent.EntityPlaceEvent(BlockSnapshot.create(level.dimension(),level,pos),level.getBlockState(pos.below()),player) {
                @Override public BlockState getPlacedBlock() {return state;}
                @Override public BlockState getState() {return state;}
            };
            PathAbilityEffects.secondary(() -> NeoForge.EVENT_BUS.post(event));
            if(event.isCanceled() || !level.isEmptyBlock(pos) || !level.setBlock(pos,state,3)
                || !(level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal)) {remaining.add(offset);continue;}
            crystal.owner=owner;
            crystal.retained=true;
            crystal.expires=Long.MAX_VALUE;
            crystal.setChanged();
        }
        if(remaining.isEmpty())discard();
        else if(remaining.size()!=offsets.size())layout(remaining);
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        if(owner!=null) {tag.putUUID("owner",owner);tag.putString("owner_name",ownerName);}
        tag.put("algorithm",algorithm.copy());
        tag.put("layout",entityData.get(LAYOUT).copy());
        tag.putLong("expires",expires);
        tag.putInt("waves",waves);
        tag.putBoolean("retained",retained);
        tag.putBoolean("materializing",materializing);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        owner=tag.hasUUID("owner")?tag.getUUID("owner"):null;
        ownerName=tag.getString("owner_name");
        algorithm=tag.getCompound("algorithm").copy();
        entityData.set(LAYOUT,tag.getCompound("layout").copy());
        expires=tag.getLong("expires");
        waves=Math.clamp(tag.getInt("waves"),0,Math.max(0,5-layer()));
        retained=tag.getBoolean("retained");
        materializing=tag.getBoolean("materializing");
    }
}
