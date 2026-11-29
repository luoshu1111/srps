package net.luoshu.srps.neoforge.system.path.preservation;

import it.unimi.dsi.fastutil.longs.*;
import java.util.*;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid="srps")
public final class SettledAmber implements INBTSerializable<CompoundTag> {
    private static final String DATA="srps:transfigure";
    private static final Map<ServerLevel,Set<LevelChunk>> LOADED=new IdentityHashMap<>();
    private final Long2ObjectOpenHashMap<Group> cells=new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<TransfiguredBlockEntity> supports=new Long2ObjectOpenHashMap<>();
    private final Map<CompoundTag,Group> templates=new HashMap<>();
    private long nextExpiry=Long.MAX_VALUE;

    private static final class Group {
        final CompoundTag template;
        final long expires;
        final long due;
        static final int STRIDE=6;
        final LongArrayList rows=new LongArrayList();
        int row(long pos) {
            for(int i=0;i<rows.size();i+=STRIDE)if(rows.getLong(i)==pos)return i;
            throw Texts.error("srps.transfigure.invalid_chunk_record");
        }
        void remove(long pos) {
            int at=row(pos),last=rows.size()-STRIDE;
            if(at!=last)System.arraycopy(rows.elements(),last,rows.elements(),at,STRIDE);
            rows.size(last);
        }
        Group(CompoundTag tag) {
            template=tag;expires=tag.getCompound("TileEntityData").getLong("expires");
            due=tag.getCompound("NeoForgeData").getCompound(DATA).getLong("remaining")<0?expires-2:expires;
        }
    }
    private void add(long pos,Group group,UUID entity,UUID crystal,long offset) {
        cells.put(pos,group);
        group.rows.add(pos);group.rows.add(entity.getMostSignificantBits());group.rows.add(entity.getLeastSignificantBits());
        group.rows.add(crystal.getMostSignificantBits());group.rows.add(crystal.getLeastSignificantBits());group.rows.add(offset);
        nextExpiry=Math.min(nextExpiry,group.due);
    }
    public int size() {return cells.size();}
    private static boolean near(ServerLevel level,BlockPos pos,double distance) {
        for(var player:level.players())if(!player.isSpectator() && player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<=distance*distance)return true;
        return false;
    }
    public static void enable(ServerLevel level,TransfiguredBlockEntity entity) {
        if(entity.blockData==null || !entity.blockData.hasUUID("crystal_id") || !entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()))return;
        var lifetime=entity.getPersistentData().getCompound(DATA);
        lifetime.putBoolean("compact",true);
        if(entity.isAlive() && !entity.noPhysics && !entity.isNoGravity() && !entity.isOnFire() && entity.getDeltaMovement().lengthSqr()==0)
            pack(level,entity,lifetime);
    }

    public static boolean pack(ServerLevel level,TransfiguredBlockEntity entity,CompoundTag lifetime) {
        var pos=entity.blockPosition();var tag=entity.blockData;
        if(!lifetime.getBoolean("compact") || tag==null || !entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()) || !tag.hasUUID("crystal_id")
            || !lifetime.contains("expires") || tag.getLong("expires")!=lifetime.getLong("expires")
            || tag.getLong("expires")-level.getGameTime()-1>lifetime.getLong("remaining") || lifetime.getLong("remaining")<=2
            || tag.getBoolean("retained") || entity.hasCustomName() || entity.isPassenger() || entity.isVehicle()
            || entity.isCurrentlyGlowing() || entity.isInvisible() || !entity.getTags().isEmpty()
            || entity.getX()!=pos.getX()+.5 || entity.getZ()!=pos.getZ()+.5 || entity.getY()!=pos.getY()
            || !level.getBlockState(pos).is(Blocks.AIR) || near(level,pos,12))return false;
        var growth=tag.getCompound("growth");
        if(growth.getBoolean("pending") || growth.getInt("waves")>0 || PhasingEntities.active(entity) || entity.resizeScale()!=1)return false;
        var below=pos.below();var floor=level.getBlockState(below);
        boolean movingSupport=!TransfiguredBlockEntity.inertSupport(floor,level,below);
        if(movingSupport) {
            var base=entity.entitySupport();
            if(!floor.isAir() || base==null || !base.blockPosition().equals(below)
                || !entity.restingOnSupport() || !base.restingOnSupport())return false;
        }
        var chunk=level.getChunkAt(pos);var storage=chunk.getData(SrpsPathData.SETTLED_AMBER);
        if(storage.cells.containsKey(pos.asLong()))return false;
        var template=entity.saveWithoutId(new CompoundTag());
        template.remove("Pos");template.remove("UUID");
        var carried=template.getCompound("TileEntityData");var algorithm=carried.getCompound("algorithm");
        var crystal=carried.getUUID("crystal_id");long offset=algorithm.getLong("offset");
        carried.remove("crystal_id");algorithm.remove("offset");
        template.getCompound("NeoForgeData").getCompound(DATA).putLong("remaining",
            lifetime.getLong("remaining")-(tag.getLong("expires")-level.getGameTime()));
        var group=storage.templates.computeIfAbsent(template,Group::new);
        storage.add(pos.asLong(),group,entity.getUUID(),crystal,offset);
        if(!level.setBlock(pos,SrpsBlocks.SETTLED_AMBER.get().defaultBlockState(),Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
            forget(level,pos);return false;
        }
        entity.discard();chunk.setUnsaved(true);track(level,chunk);
        if(movingSupport) {
            storage.supports.put(pos.asLong(),entity.entitySupport());
            level.scheduleTick(pos,SrpsBlocks.SETTLED_AMBER.get(),1);
        }
        return true;
    }
    public static boolean contains(ServerLevel level,BlockPos pos) {
        var chunk=level.getChunkAt(pos);
        return chunk.hasData(SrpsPathData.SETTLED_AMBER) && chunk.getData(SrpsPathData.SETTLED_AMBER).cells.containsKey(pos.asLong());
    }
    static boolean extendWallCell(ServerLevel level, BlockPos pos, long now, int seconds, int bonus) {
        var chunk = level.getChunkAt(pos);
        if (!chunk.hasData(SrpsPathData.SETTLED_AMBER)) return false;
        var group = chunk.getData(SrpsPathData.SETTLED_AMBER).cells.get(pos.asLong());
        if (group == null || group.expires <= now) return false;
        long deadline = AmberCrystals.wallDeadline(now, group.expires, seconds, bonus);
        if (deadline > group.expires) {
            int row = group.row(pos.asLong());
            var id = new UUID(group.rows.getLong(row+1), group.rows.getLong(row+2));
            wake(level,pos);
            if (level.getEntity(id) instanceof TransfiguredBlockEntity entity)
                net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks.refreshAmber(entity, now, deadline);
        }
        return true;
    }
    static void wakeForRefresh(ServerLevel level, LevelChunk chunk, BlockPos center, double rangeSquared, long now, long deadline) {
        if (!chunk.hasData(SrpsPathData.SETTLED_AMBER)) return;
        var storage = chunk.getData(SrpsPathData.SETTLED_AMBER);
        var nearby = new LongArrayList();
        for (var entry : storage.cells.long2ObjectEntrySet()) {
            long expires = entry.getValue().expires;
            if (expires > now && expires < deadline && center.distSqr(BlockPos.of(entry.getLongKey())) <= rangeSquared)
                nearby.add(entry.getLongKey());
        }
        for (int i=0; i<nearby.size(); i++) wake(level, BlockPos.of(nearby.getLong(i)));
    }
    static UUID batch(ServerLevel level,BlockPos pos) {
        var chunk=level.getChunkAt(pos);
        if(!chunk.hasData(SrpsPathData.SETTLED_AMBER))return null;
        var group=chunk.getData(SrpsPathData.SETTLED_AMBER).cells.get(pos.asLong());
        if(group==null)return null;
        var algorithm=group.template.getCompound("TileEntityData").getCompound("algorithm");
        return algorithm.hasUUID("batch")?algorithm.getUUID("batch"):null;
    }
    private static boolean supports(TransfiguredBlockEntity base,BlockPos below) {
        return base!=null && base.isAlive() && base.isAddedToLevel() && base.blockPosition().equals(below)
            && base.canBeCollidedWith() && base.getBoundingBox().maxY==below.getY()+1 && base.restingOnSupport();
    }
    public static void checkSupport(ServerLevel level,BlockPos pos) {
        var chunk=level.getChunkAt(pos);long key=pos.asLong();
        if(chunk.hasData(SrpsPathData.SETTLED_AMBER)) {
            var storage=chunk.getData(SrpsPathData.SETTLED_AMBER);
            if(storage.cells.containsKey(key)) {
                var below=pos.below();var floor=level.getBlockState(below);
                if(TransfiguredBlockEntity.inertSupport(floor,level,below)) {storage.supports.remove(key);return;}
                if(floor.isAir()) {
                    var base=storage.supports.get(key);
                    if(!supports(base,below)) {
                        var found=level.getEntitiesOfClass(TransfiguredBlockEntity.class,new AABB(below),e -> supports(e,below));
                        base=found.isEmpty()?null:found.getFirst();
                        if(base!=null)storage.supports.put(key,base);
                    }
                    if(base!=null) {level.scheduleTick(pos,SrpsBlocks.SETTLED_AMBER.get(),1);return;}
                }
            }
        }
        wake(level,pos);
    }
    public static void wake(ServerLevel level,BlockPos pos) {
        if(!level.getBlockState(pos).is(SrpsBlocks.SETTLED_AMBER.get()))return;
        var chunk=level.getChunkAt(pos);
        var storage=chunk.getData(SrpsPathData.SETTLED_AMBER);
        var group=storage.cells.get(pos.asLong());long now=level.getGameTime();
        if(group==null || group.expires<=now) {level.removeBlock(pos,false);return;}
        int row=group.row(pos.asLong());var rows=group.rows;
        var id=new UUID(rows.getLong(row+1),rows.getLong(row+2));
        var crystal=new UUID(rows.getLong(row+3),rows.getLong(row+4));
        if(level.getEntity(id) instanceof TransfiguredBlockEntity existing && existing.isAlive() && existing.blockData!=null
            && existing.blockData.hasUUID("crystal_id") && crystal.equals(existing.blockData.getUUID("crystal_id"))) {
            level.removeBlock(pos,false);return;
        }
        var saved=group.template.copy();
        saved.putUUID("UUID",id);
        var coords=new ListTag();
        coords.add(DoubleTag.valueOf(pos.getX()+.5));coords.add(DoubleTag.valueOf(pos.getY()));coords.add(DoubleTag.valueOf(pos.getZ()+.5));
        saved.put("Pos",coords);
        var tag=saved.getCompound("TileEntityData");
        tag.putUUID("crystal_id",crystal);tag.getCompound("algorithm").putLong("offset",rows.getLong(row+5));
        var data=saved.getCompound("NeoForgeData").getCompound(DATA);
        data.putLong("remaining",Math.max(1,data.getLong("remaining")+(group.expires-now)));
        var entity=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);
        entity.load(saved);
        entity.restoredAt(now);
        if(!level.addFreshEntity(entity)) {level.scheduleTick(pos,SrpsBlocks.SETTLED_AMBER.get(),20);return;}
        if(storage.cells.get(pos.asLong())==group && level.getBlockState(pos).is(SrpsBlocks.SETTLED_AMBER.get())) {
            if(!level.removeBlock(pos,false))entity.discard();
            else if(storage.cells.containsKey(pos.above().asLong()))storage.supports.put(pos.above().asLong(),entity);
        }
    }
    public static void forget(ServerLevel level,BlockPos pos) {
        var chunk=level.getChunkAt(pos);
        if(!chunk.hasData(SrpsPathData.SETTLED_AMBER))return;
        var storage=chunk.getData(SrpsPathData.SETTLED_AMBER);
        storage.supports.remove(pos.asLong());
        var group=storage.cells.remove(pos.asLong());
        if(group!=null) {
            group.remove(pos.asLong());
            if(group.rows.isEmpty())storage.templates.remove(group.template);
        }
        if(storage.cells.isEmpty()) {
            chunk.removeData(SrpsPathData.SETTLED_AMBER);
            var tracked=LOADED.get(level);if(tracked!=null)tracked.remove(chunk);
        }
        chunk.setUnsaved(true);
    }
    private static void track(ServerLevel level,LevelChunk chunk) {
        LOADED.computeIfAbsent(level,key -> Collections.newSetFromMap(new IdentityHashMap<>())).add(chunk);
    }
    @SubscribeEvent public static void load(ChunkEvent.Load event) {
        if(event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk
            && chunk.hasData(SrpsPathData.SETTLED_AMBER))track(level,chunk);
    }
    @SubscribeEvent public static void unload(ChunkEvent.Unload event) {
        if(event.getLevel() instanceof ServerLevel level) {
            var chunks=LOADED.get(level);if(chunks!=null)chunks.remove(event.getChunk());
        }
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {if(event.getLevel() instanceof ServerLevel level)LOADED.remove(level);}
    @SubscribeEvent public static void tick(LevelTickEvent.Post event) {
        if(!(event.getLevel() instanceof ServerLevel level))return;
        var chunks=LOADED.get(level);if(chunks==null || chunks.isEmpty())return;
        long now=level.getGameTime();
        for(var chunk:List.copyOf(chunks)) {
            var storage=chunk.getData(SrpsPathData.SETTLED_AMBER);
            if(storage.nextExpiry<=now) {
                var expired=new LongArrayList();
                for(var group:storage.templates.values())if(group.due<=now)
                    for(int i=0;i<group.rows.size();i+=Group.STRIDE)expired.add(group.rows.getLong(i));
                for(int i=0;i<expired.size();i++) {
                    var pos=BlockPos.of(expired.getLong(i));
                    if(level.getBlockState(pos).is(SrpsBlocks.SETTLED_AMBER.get()))wake(level,pos);
                    else forget(level,pos);
                }
                storage.nextExpiry=storage.templates.values().stream().mapToLong(group -> group.due).min().orElse(Long.MAX_VALUE);
            }
        }
        if((now & 3)==0)for(var player:level.players())if(!player.isSpectator())wakeNearby(level,player);
    }
    private static void wakeNearby(ServerLevel level,ServerPlayer player) {
        int px=player.getBlockX(),pz=player.getBlockZ();
        for(int cx=(px-8)>>4;cx<=(px+8)>>4;cx++)for(int cz=(pz-8)>>4;cz<=(pz+8)>>4;cz++) {
            var chunk=level.getChunkSource().getChunkNow(cx,cz);
            if(chunk==null || !chunk.hasData(SrpsPathData.SETTLED_AMBER))continue;
            var storage=chunk.getData(SrpsPathData.SETTLED_AMBER);
            for(int x=Math.max(cx<<4,px-8);x<=Math.min((cx<<4)+15,px+8);x++)
                for(int z=Math.max(cz<<4,pz-8);z<=Math.min((cz<<4)+15,pz+8);z++) {
                    double dx=x+.5-player.getX(),dz=z+.5-player.getZ(),vertical=64-dx*dx-dz*dz;
                    if(vertical<0)continue;
                    double dy=Math.sqrt(vertical);
                    int end=(int)Math.floor(player.getY()-.5+dy);
                    for(int y=(int)Math.ceil(player.getY()-.5-dy);y<=end;y++) {
                        long key=BlockPos.asLong(x,y,z);
                        if(storage.cells.containsKey(key))wake(level,BlockPos.of(key));
                    }
                }
        }
    }
    @Override public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        var groups=new ListTag();
        for(var group:templates.values()) {
            var tag=new CompoundTag();tag.put("entity",group.template.copy());tag.putLongArray("cells",group.rows.toLongArray());groups.add(tag);
        }
        var result=new CompoundTag();result.put("groups",groups);return result;
    }
    @Override public void deserializeNBT(HolderLookup.Provider provider,CompoundTag tag) {
        cells.clear();supports.clear();templates.clear();nextExpiry=Long.MAX_VALUE;
        for(var value:tag.getList("groups",Tag.TAG_COMPOUND)) {
            var saved=(CompoundTag)value;var template=saved.getCompound("entity");
            var group=templates.computeIfAbsent(template,Group::new);var rows=saved.getLongArray("cells");
            if(rows.length%Group.STRIDE!=0)throw Texts.error("srps.transfigure.invalid_chunk_record");
            group.rows.addElements(group.rows.size(),rows);
            for(int i=0;i<rows.length;i+=Group.STRIDE)
                if(cells.put(rows[i],group)!=null)throw Texts.error("srps.transfigure.invalid_chunk_record");
            nextExpiry=Math.min(nextExpiry,group.due);
        }
    }
}
