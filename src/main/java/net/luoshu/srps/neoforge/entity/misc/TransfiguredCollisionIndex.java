package net.luoshu.srps.neoforge.entity.misc;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="srps")
public final class TransfiguredCollisionIndex {
    private static final HashMap<ServerLevel,TransfiguredCollisionIndex> LEVELS=new HashMap<>();
    private final Long2ObjectOpenHashMap<ArrayList<Entry>> cells=new Long2ObjectOpenHashMap<>();
    private final IdentityHashMap<Entity,Entry> entries=new IdentityHashMap<>();
    private long tick=Long.MIN_VALUE,query;
    private boolean usable=true;
    private TransfiguredCollisionIndex() {}
    private static final class Entry {
        final Entity entity;
        AABB bounds;
        VoxelShape shape;
        long seen;
        int x0,y0,z0,x1,y1,z1;
        Entry(Entity entity) {this.entity=entity;}
    }
    public static List<VoxelShape> collisions(ServerLevel level,Entity source,AABB box) {
        if(box.getSize()<1e-7)return List.of();
        var index=LEVELS.computeIfAbsent(level,key -> new TransfiguredCollisionIndex());
        if(index.tick!=level.getGameTime()) {
            if(index.tick<level.getGameTime()-1 || !index.usable) {
                index.cells.clear();index.entries.clear();index.usable=true;
                for(var entity:level.getAllEntities())index.add(entity);
            }
            index.tick=level.getGameTime();
        }
        var originalBox=box;box=box.inflate(1e-7);
        int x0=Mth.floor(box.minX/2),y0=Mth.floor(box.minY/2),z0=Mth.floor(box.minZ/2);
        int x1=Mth.floor(box.maxX/2),y1=Mth.floor(box.maxY/2),z1=Mth.floor(box.maxZ/2);
        if(!index.usable || ((double)x1-x0+1)*((double)y1-y0+1)*((double)z1-z0+1)>4096)return level.getEntityCollisions(source,originalBox);
        var shapes=new ArrayList<VoxelShape>();long query=++index.query;
        for(int x=x0;x<=x1;x++)for(int y=y0;y<=y1;y++)for(int z=z0;z<=z1;z++) {
            var cell=index.cells.get(BlockPos.asLong(x,y,z));if(cell==null)continue;
            for(var entry:cell) {
                if(entry.seen==query)continue;entry.seen=query;
                var entity=entry.entity;
                if(entity==source || !entry.bounds.intersects(box))continue;
                boolean added=entity instanceof PartEntity<?> part?part.getParent().isAddedToLevel():entity.isAddedToLevel();
                if(entity.isRemoved() || !added || entity.level()!=level
                    || entity.isSpectator() || !source.canCollideWith(entity))continue;
                if(source instanceof TransfiguredBlockEntity carried && entity instanceof TransfiguredBlockEntity base)
                    carried.noteSupport(base,entry.bounds);
                if(entry.shape==null)entry.shape=Shapes.create(entry.bounds);
                shapes.add(entry.shape);
            }
        }
        return shapes;
    }
    private void add(Entity entity) {
        var entry=entries.computeIfAbsent(entity,Entry::new);update(entry);
        if(entity.isMultipartEntity())for(var part:entity.getParts())add(part);
    }
    private void update(Entry entry) {
        var box=entry.entity.getBoundingBox();
        if(box==entry.bounds)return;
        int x0=Mth.floor(box.minX/2),y0=Mth.floor(box.minY/2),z0=Mth.floor(box.minZ/2);
        int x1=Mth.floor(box.maxX/2),y1=Mth.floor(box.maxY/2),z1=Mth.floor(box.maxZ/2);
        if(((double)x1-x0+1)*((double)y1-y0+1)*((double)z1-z0+1)>4096) {usable=false;return;}
        boolean changed=entry.bounds==null || entry.x0!=x0 || entry.y0!=y0 || entry.z0!=z0 || entry.x1!=x1 || entry.y1!=y1 || entry.z1!=z1;
        if(changed && entry.bounds!=null)for(int x=entry.x0;x<=entry.x1;x++)for(int y=entry.y0;y<=entry.y1;y++)for(int z=entry.z0;z<=entry.z1;z++) {
            long key=BlockPos.asLong(x,y,z);var cell=cells.get(key);cell.remove(entry);if(cell.isEmpty())cells.remove(key);
        }
        entry.bounds=box;entry.shape=null;
        entry.x0=x0;entry.y0=y0;entry.z0=z0;entry.x1=x1;entry.y1=y1;entry.z1=z1;
        if(changed)for(int x=x0;x<=x1;x++)for(int y=y0;y<=y1;y++)for(int z=z0;z<=z1;z++)
            cells.computeIfAbsent(BlockPos.asLong(x,y,z),key -> new ArrayList<>()).add(entry);
    }
    public static void boundsChanged(Entity entity) {
        if(!(entity.level() instanceof ServerLevel level))return;
        var index=LEVELS.get(level);if(index==null)return;
        var entry=index.entries.get(entity);if(entry!=null)index.update(entry);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void joined(EntityJoinLevelEvent event) {
        if(!(event.getLevel() instanceof ServerLevel level))return;
        var index=LEVELS.get(level);if(index!=null)index.add(event.getEntity());
    }
    private void remove(Entity entity) {
        var entry=entries.remove(entity);
        if(entry!=null && entry.bounds!=null)for(int x=entry.x0;x<=entry.x1;x++)for(int y=entry.y0;y<=entry.y1;y++)for(int z=entry.z0;z<=entry.z1;z++) {
            long key=BlockPos.asLong(x,y,z);var cell=cells.get(key);
            if(cell!=null) {cell.remove(entry);if(cell.isEmpty())cells.remove(key);}
        }
        if(entity.isMultipartEntity())for(var part:entity.getParts())remove(part);
    }
    @SubscribeEvent public static void left(EntityLeaveLevelEvent event) {
        if(!(event.getLevel() instanceof ServerLevel level))return;
        var index=LEVELS.get(level);if(index!=null)index.remove(event.getEntity());
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        LEVELS.entrySet().removeIf(entry -> entry.getValue().tick<entry.getKey().getGameTime()-1);
    }
    @SubscribeEvent public static void unloaded(LevelEvent.Unload event) {
        if(event.getLevel() instanceof ServerLevel level)LEVELS.remove(level);
    }
}
