package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.system.path.preservation.SettledAmber;
import java.util.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import com.mojang.authlib.GameProfile;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;

@EventBusSubscriber(modid="srps")
public final class TransfiguredBlocks {
    private static final String DATA="srps:transfigure";
    private static final String FOLLOWER="srps:transfigure_part";
    private static final int STAGED=Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private TransfiguredBlocks() {}
    private static final Map<ServerLevel,NavigableMap<Long,Set<TransfiguredBlockEntity>>> EXPIRIES=new HashMap<>();

    public static void trackExpiry(TransfiguredBlockEntity entity) {
        if(!(entity.level() instanceof ServerLevel level))return;
        var data=entity.getPersistentData().getCompound(DATA);
        if(!data.contains("remaining") || data.contains("expires") || entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()))return;
        long now=level.getGameTime();
        long due=data.contains("terrainDeadline")?data.getLong("terrainDeadline"):now+Math.clamp(data.getLong("remaining"),1L,Long.MAX_VALUE-now);
        data.putLong("terrainDeadline",due);
        long restoreAt=Math.max(due,resizeDeadline(entity));
        if(entity.terrainExpiryCheck!=restoreAt) {
            forgetExpiry(entity);
            schedule(level,entity,restoreAt);
        }
    }
    private static long resizeDeadline(TransfiguredBlockEntity entity) {
        var resize=entity.getExistingDataOrNull(SrpsPathData.RESIZE);
        return resize==null?Long.MIN_VALUE:resize.expires();
    }
    private static void schedule(ServerLevel level,TransfiguredBlockEntity entity,long time) {
        entity.terrainExpiryCheck=time;
        EXPIRIES.computeIfAbsent(level,key -> new TreeMap<>()).computeIfAbsent(time,key -> new LinkedHashSet<>()).add(entity);
    }
    public static void forgetExpiry(TransfiguredBlockEntity entity) {
        if(entity.terrainExpiryCheck==Long.MIN_VALUE || !(entity.level() instanceof ServerLevel level))return;
        var queue=EXPIRIES.get(level);
        if(queue!=null) {
            var group=queue.get(entity.terrainExpiryCheck);
            if(group!=null && group.remove(entity) && group.isEmpty())queue.remove(entity.terrainExpiryCheck);
            if(queue.isEmpty())EXPIRIES.remove(level);
        }
        entity.terrainExpiryCheck=Long.MIN_VALUE;
    }
    @SubscribeEvent public static void expireTerrain(LevelTickEvent.Post event) {
        if(!(event.getLevel() instanceof ServerLevel level))return;
        var queue=EXPIRIES.get(level);
        if(queue==null)return;
        long now=level.getGameTime(),start=System.nanoTime();
        while(!queue.isEmpty() && queue.firstKey()<=now) {
            var entry=queue.firstEntry();
            var iterator=entry.getValue().iterator();
            var entity=iterator.next();
            iterator.remove();
            if(entry.getValue().isEmpty())queue.remove(entry.getKey());
            entity.terrainExpiryCheck=Long.MIN_VALUE;
            if(!entity.isRemoved() && entity.isAddedToLevel()) {
                var pos=entity.blockPosition();
                if(level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null)schedule(level,entity,now+20);
                else {
                    entity.getPersistentData().getCompound(DATA).putLong("remaining",1);
                    tick(entity);
                }
            }
            if(System.nanoTime()-start>=2_000_000)break;
        }
        if(queue.isEmpty())EXPIRIES.remove(level,queue);
    }
    @SubscribeEvent public static void unloaded(LevelEvent.Unload event) {
        if(event.getLevel() instanceof ServerLevel level)EXPIRIES.remove(level);
    }
    public static void refreshAmber(TransfiguredBlockEntity entity, long now, long deadline) {
        if (!entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()) || entity.blockData == null) return;
        long expires = entity.blockData.getLong("expires");
        if (expires <= now || expires >= deadline) return;
        entity.blockData.putLong("expires", deadline);
        var lifetime = entity.getPersistentData().getCompound(DATA);
        if (lifetime.contains("expires")) lifetime.putLong("expires", deadline);
    }
    public static long durationTicks(double seconds) {
        if(!Double.isFinite(seconds) || seconds<=0 || seconds>Long.MAX_VALUE/20.0)return 0;
        return Math.max(1,(long)Math.ceil(seconds*20));
    }
    public static boolean accessible(ServerPlayer player,BlockPos pos) {
        var level=player.serverLevel();
        return !player.isSpectator() && player.mayBuild() && level.isInWorldBounds(pos) && level.hasChunkAt(pos)
            && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player,pos);
    }
    public static boolean legal(BlockState state,ServerLevel level,BlockPos pos) {
        return !state.isAir() && !state.liquid() && state.getDestroySpeed(level,pos)>=0
            && (state.hasBlockEntity() || state.getPistonPushReaction()!=PushReaction.BLOCK);
    }
    static BlockPos partner(BlockState state,BlockPos pos) {
        if(state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF))
            return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.LOWER?pos.above():pos.below();
        if(state.getBlock() instanceof BedBlock)
            return pos.relative(state.getValue(BedBlock.PART)==BedPart.FOOT?state.getValue(BedBlock.FACING):state.getValue(BedBlock.FACING).getOpposite());
        if(state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE)!=ChestType.SINGLE)
            return pos.relative(ChestBlock.getConnectedDirection(state));
        return null;
    }
    public static TransfiguredBlockEntity create(ServerPlayer player,BlockPos pos,double seconds) {
        long ticks=durationTicks(seconds);
        if(ticks==0 || !accessible(player,pos))return null;
        var level=player.serverLevel();var state=level.getBlockState(pos);
        if(!legal(state,level,pos))return null;
        var other=partner(state,pos);
        if(other!=null)return other.getY()<pos.getY()?createPair(player,other,pos,seconds):createPair(player,pos,other,seconds);
        var broken=new BlockEvent.BreakEvent(level,pos,state,player);
        PathAbilityEffects.secondary(() -> NeoForge.EVENT_BUS.post(broken));
        if(broken.isCanceled() || !level.getBlockState(pos).equals(state) || !accessible(player,pos))return null;
        var blockEntity=level.getBlockEntity(pos);
        if(state.hasBlockEntity() && blockEntity==null)return null;
        var entity=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);
        var carried=state.hasProperty(BlockStateProperties.WATERLOGGED)?state.setValue(BlockStateProperties.WATERLOGGED,false):state;
        entity.initialize(carried,pos);
        if(blockEntity!=null)entity.blockData=blockEntity.saveWithoutMetadata(level.registryAccess());
        var appearance=new CompoundTag();
        if(blockEntity!=null)appearance.put("blockEntity",blockEntity.getUpdateTag(level.registryAccess()));
        entity.appearance(appearance);
        var data=new CompoundTag();data.putLong("remaining",ticks);data.putUUID("owner",player.getUUID());data.putString("ownerName",player.getGameProfile().getName());
        if(blockEntity instanceof AmberCrystalBlockEntity temporary)data.putLong("expires",temporary.expires);
        entity.getPersistentData().put(DATA,data);
        var replacement=state.getFluidState().createLegacyBlock();
        if(blockEntity!=null)level.removeBlockEntity(pos);
        if(!level.setBlock(pos,replacement,3)) {
            if(blockEntity!=null)level.setBlockEntity(blockEntity);
            return null;
        }
        if(!level.addFreshEntity(entity)) {
            if(level.getBlockState(pos).equals(replacement) && level.setBlock(pos,state,3))restoreData(level,pos,entity);
            return null;
        }
        return entity;
    }
    public static TransfiguredBlockEntity parent(TransfiguredBlockEntity part) {
        var link=part.getPersistentData().getCompound(FOLLOWER);
        return part.level() instanceof ServerLevel world && link.hasUUID("parent")
            && world.getEntity(link.getUUID("parent")) instanceof TransfiguredBlockEntity parent ? parent : null;
    }
    public static void tick(TransfiguredBlockEntity entity) {
        if(entity.level() instanceof ServerLevel world
            && entity.getPersistentData().contains(FOLLOWER)) {
            var part=entity;
            part.blocksBuilding=false;
            var link=part.getPersistentData().getCompound(FOLLOWER);
            var parent=parent(part);
            if(parent!=null) {
                part.time=0;
                var offset=BlockPos.of(link.getLong("offset"));
                float scale=parent.resizeScale();
                part.setResizeScale(scale);
                part.setPos(parent.getX()+scale*offset.getX(),parent.getY()+scale*offset.getY(),parent.getZ()+scale*offset.getZ());
                part.setDeltaMovement(parent.getDeltaMovement());
            } else if(++part.time>100 && world.hasChunkAt(BlockPos.of(link.getLong("parentPos"))))part.discard();
            return;
        }
        if(!(entity.level() instanceof ServerLevel level)
            || !entity.getPersistentData().contains(DATA))return;
        entity.blocksBuilding=true;
        var data=entity.getPersistentData().getCompound(DATA);
        boolean retained=entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()) && entity.blockData!=null && entity.blockData.getBoolean("retained");
        long now=level.getGameTime();
        boolean crystalExpired=data.contains("expires") && now>=data.getLong("expires");
        if(crystalExpired) {
            if(!retained) {entity.discard();return;}
            data.putLong("remaining",1);
        }
        long remaining=data.getLong("remaining");
        boolean resumed=entity.resumedThisTick(now);
        if(remaining<=1 && !resumed && (crystalExpired || now>=resizeDeadline(entity))) {
            if(retained && entity.time++%20!=0)return;
            var player=data.hasUUID("owner")?level.getServer().getPlayerList().getPlayer(data.getUUID("owner")):null;
            if(data.hasUUID("owner") && (player==null || player.level()!=level))
                player=FakePlayerFactory.get(level,new GameProfile(data.getUUID("owner"),data.getString("ownerName")));
            boolean restored=player!=null && player.level()==level && restore(player,entity);
            if(retained && !restored)return;
            discardPartner(level,entity);entity.discard();return;
        }
        if(!resumed && remaining>1)data.putLong("remaining",remaining-1);
        if(entity.restingOnSupport()) {
            if(data.getBoolean("compact") && ((entity.tickCount+entity.getId()) & 3)==0 && !retained
                && SettledAmber.pack(level,entity,data))return;
        } else {
            entity.clearSupport();
            if(!entity.isNoGravity())entity.setDeltaMovement(entity.getDeltaMovement().add(0,-.04,0));
            entity.move(MoverType.SELF,entity.getDeltaMovement());
            entity.setDeltaMovement(entity.getDeltaMovement().multiply(.98,entity.onGround()?0:.98,.98));
        }
        if(data.get("pair") instanceof CompoundTag pair && pair.hasUUID("entity") && level.getEntity(pair.getUUID("entity")) instanceof TransfiguredBlockEntity part) {
            var offset=BlockPos.of(pair.getLong("offset"));
            part.setPos(entity.getX()+offset.getX(),entity.getY()+offset.getY(),entity.getZ()+offset.getZ());
            part.getPersistentData().getCompound(FOLLOWER).putLong("parentPos",entity.blockPosition().asLong());
        }
        if(entity.getY()<level.getMinBuildHeight()-64) {discardPartner(level,entity);entity.discard();}
    }
    public static boolean restore(ServerPlayer player,TransfiguredBlockEntity entity) {
        if(player.level()!=entity.level())return false;
        var lifetime=entity.getPersistentData().getCompound(DATA);
        if(lifetime.contains("expires") && player.level().getGameTime()>=lifetime.getLong("expires")
            && !(entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()) && entity.blockData!=null && entity.blockData.getBoolean("retained")))return false;
        if(entity.getPersistentData().getCompound(DATA).contains("pair"))return restorePair(player,entity);
        var level=player.serverLevel();var origin=entity.blockPosition();var state=entity.getBlockState();
        for(var pos:List.of(origin,origin.above(),origin.north(),origin.south(),origin.west(),origin.east(),origin.below())) {
            if(!accessible(player,pos))continue;
            var before=level.getBlockState(pos);
            if(!(before.isAir() || before.liquid()) || !state.canSurvive(level,pos)
                || !level.isUnobstructed(entity,state.getCollisionShape(level,pos,CollisionContext.of(entity)).move(pos.getX(),pos.getY(),pos.getZ())))continue;
            var placement=new BlockEvent.EntityPlaceEvent(BlockSnapshot.create(level.dimension(),level,pos),level.getBlockState(pos.below()),player) {
                @Override public BlockState getPlacedBlock() {return state;}
                @Override public BlockState getState() {return state;}
            };
            PathAbilityEffects.secondary(() -> NeoForge.EVENT_BUS.post(placement));
            if(!placement.isCanceled() && level.getBlockState(pos).equals(before) && level.setBlock(pos,state,3)) {
                restoreData(level,pos,entity);
                return true;
            }
        }
        return false;
    }
    private static void restoreData(ServerLevel level,BlockPos pos,TransfiguredBlockEntity entity) {
        var blockEntity=level.getBlockEntity(pos);
        if(blockEntity==null || entity.blockData==null)return;
        blockEntity.loadWithComponents(entity.blockData.copy(),level.registryAccess());
        blockEntity.setChanged();
        if(blockEntity instanceof AmberCrystalBlockEntity crystal)
            AmberCrystals.register(level,crystal);
        var state=level.getBlockState(pos);
        level.sendBlockUpdated(pos,state,state,3);
    }
    private static TransfiguredBlockEntity captured(ServerLevel level,BlockPos pos) {
        var entity=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);
        entity.initialize(level.getBlockState(pos),pos);
        var blockEntity=level.getBlockEntity(pos);
        if(blockEntity!=null)entity.blockData=blockEntity.saveWithoutMetadata(level.registryAccess());
        var appearance=new CompoundTag();
        if(blockEntity!=null)appearance.put("blockEntity",blockEntity.getUpdateTag(level.registryAccess()));
        entity.appearance(appearance);
        return entity;
    }
    private static void notifyPair(ServerLevel level,List<BlockPos> positions) {
        for(var pos:positions) {
            var state=level.getBlockState(pos);
            level.blockUpdated(pos,state.getBlock());
            state.updateNeighbourShapes(level,pos,Block.UPDATE_ALL);
        }
    }
    private static boolean setPair(ServerLevel level,List<BlockPos> positions,List<BlockState> states) {
        boolean success=true;
        for(int i=0;i<positions.size();i++) {
            level.removeBlockEntity(positions.get(i));
            success&=level.setBlock(positions.get(i),states.get(i),STAGED);
        }
        return success;
    }
    private static TransfiguredBlockEntity createPair(ServerPlayer player,BlockPos pos,BlockPos other,double seconds) {
        var level=player.serverLevel();var positions=List.of(pos,other);
        if(!accessible(player,other))return null;
        var states=positions.stream().map(level::getBlockState).toList();
        if(!states.get(0).is(states.get(1).getBlock()) || !pos.equals(partner(states.get(1),other)))return null;
        for(int i=0;i<2;i++) {
            var at=positions.get(i);var state=states.get(i);
            if(!legal(state,level,at) || state.hasBlockEntity() && level.getBlockEntity(at)==null)return null;
            var broken=new BlockEvent.BreakEvent(level,at,state,player);
            PathAbilityEffects.secondary(() -> NeoForge.EVENT_BUS.post(broken));
            if(broken.isCanceled())return null;
        }
        for(int i=0;i<2;i++)if(!accessible(player,positions.get(i)) || !level.getBlockState(positions.get(i)).equals(states.get(i)))return null;
        var root=captured(level,pos);var part=captured(level,other);var entities=List.of(root,part);
        var data=new CompoundTag();data.putLong("remaining",durationTicks(seconds));data.putUUID("owner",player.getUUID());
        data.putString("ownerName",player.getGameProfile().getName());
        var pair=new CompoundTag();pair.putLong("offset",other.subtract(pos).asLong());
        pair.put("state",NbtUtils.writeBlockState(states.get(1)));pair.putUUID("entity",part.getUUID());
        if(part.blockData!=null)pair.put("blockData",part.blockData.copy());
        data.put("pair",pair);root.getPersistentData().put(DATA,data);root.blocksBuilding=true;
        var link=new CompoundTag();link.putUUID("parent",root.getUUID());link.putLong("offset",other.subtract(pos).asLong());
        link.putLong("parentPos",pos.asLong());part.getPersistentData().put(FOLLOWER,link);part.blocksBuilding=false;
        var appearance=root.appearance().copy();
        appearance.put("state",NbtUtils.writeBlockState(states.get(1)));appearance.putLong("offset",other.subtract(pos).asLong());
        appearance.put("partnerBlockEntity",part.appearance().getCompound("blockEntity").copy());root.appearance(appearance);
        var hidden=part.appearance().copy();hidden.putBoolean("follower",true);part.appearance(hidden);
        var replacements=states.stream().map(s -> s.getFluidState().createLegacyBlock()).toList();
        if(!setPair(level,positions,replacements) || !level.addFreshEntity(root) || !level.addFreshEntity(part)) {
            root.discard();part.discard();setPair(level,positions,states);
            for(int i=0;i<2;i++)restoreData(level,positions.get(i),entities.get(i));
            notifyPair(level,positions);return null;
        }
        notifyPair(level,positions);return root;
    }
    private static void discardPartner(ServerLevel level,TransfiguredBlockEntity entity) {
        var pair=entity.getPersistentData().getCompound(DATA).getCompound("pair");
        if(pair.hasUUID("entity") && level.getEntity(pair.getUUID("entity")) instanceof TransfiguredBlockEntity part)part.discard();
    }
    private static boolean restorePair(ServerPlayer player,TransfiguredBlockEntity entity) {
        var level=player.serverLevel();var origin=entity.blockPosition();
        var pair=entity.getPersistentData().getCompound(DATA).getCompound("pair");
        var offset=BlockPos.of(pair.getLong("offset"));
        var states=List.of(entity.getBlockState(),NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK),pair.getCompound("state")));
        var part=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);
        if(pair.contains("blockData"))part.blockData=pair.getCompound("blockData");
        var entities=List.of(entity,part);
        for(var pos:List.of(origin,origin.above(),origin.north(),origin.south(),origin.west(),origin.east(),origin.below())) {
            var positions=List.of(pos,pos.offset(offset));
            if(positions.stream().anyMatch(p -> !accessible(player,p)))continue;
            var before=positions.stream().map(level::getBlockState).toList();
            boolean allowed=true;
            for(int i=0;i<2;i++) {
                var at=positions.get(i);var state=states.get(i);
                if(!(before.get(i).isAir() || before.get(i).liquid())
                    || !level.isUnobstructed(entity,state.getCollisionShape(level,at,CollisionContext.of(entity)).move(at.getX(),at.getY(),at.getZ()))) {allowed=false;break;}
                var placement=new BlockEvent.EntityPlaceEvent(BlockSnapshot.create(level.dimension(),level,at),level.getBlockState(at.below()),player) {
                    @Override public BlockState getPlacedBlock() {return state;}
                    @Override public BlockState getState() {return state;}
                };
                PathAbilityEffects.secondary(() -> NeoForge.EVENT_BUS.post(placement));
                if(placement.isCanceled()) {allowed=false;break;}
            }
            for(int i=0;i<2;i++)allowed&=accessible(player,positions.get(i)) && level.getBlockState(positions.get(i)).equals(before.get(i));
            if(!allowed)continue;
            boolean placed=setPair(level,positions,states);
            for(int i=0;i<2;i++)placed&=states.get(i).canSurvive(level,positions.get(i));
            if(!placed) {setPair(level,positions,before);continue;}
            for(int i=0;i<2;i++)restoreData(level,positions.get(i),entities.get(i));
            notifyPair(level,positions);discardPartner(level,entity);return true;
        }
        return false;
    }
}
