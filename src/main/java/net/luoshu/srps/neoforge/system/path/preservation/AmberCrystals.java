package net.luoshu.srps.neoforge.system.path.preservation;

import java.util.*;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.*;

@net.neoforged.fml.common.EventBusSubscriber(modid="srps")
public final class AmberCrystals {
    private static final Map<ServerLevel,Map<UUID,AmberCrystalBlockEntity>> ACTIVE=new WeakHashMap<>();
    private AmberCrystals() {}
    public static void register(ServerLevel level,AmberCrystalBlockEntity crystal) {
        if(crystal.isRemoved() || level.getBlockEntity(crystal.getBlockPos())!=crystal)return;
        var active=ACTIVE.computeIfAbsent(level,key -> new HashMap<>());
        active.values().removeIf(value -> value==crystal);active.put(crystal.id,crystal);
    }
    private static boolean live(ServerLevel level,AmberCrystalBlockEntity crystal) {
        return !crystal.isRemoved() && level.hasChunkAt(crystal.getBlockPos()) && level.getBlockEntity(crystal.getBlockPos())==crystal
            && crystal.expires>level.getGameTime();
    }
    @net.neoforged.bus.api.SubscribeEvent
    public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {ACTIVE.clear();}
    @net.neoforged.bus.api.SubscribeEvent
    public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        for(var levelEntry:new ArrayList<>(ACTIVE.entrySet())) {
            var level=levelEntry.getKey();var active=levelEntry.getValue();
            for(var entry:new ArrayList<>(active.entrySet())) {
                var crystal=entry.getValue();var pos=crystal.getBlockPos();
                if(!level.hasChunkAt(pos)) {active.remove(entry.getKey());continue;}
                if(crystal.isRemoved() || level.getBlockEntity(pos)!=crystal) {active.remove(entry.getKey());continue;}
                var player=crystal.owner==null?null:level.getPlayerByUUID(crystal.owner);
                if(crystal.expires<=level.getGameTime() || !(player instanceof ServerPlayer owner) || !player.isAlive()) {
                    level.removeBlock(pos,false);active.remove(entry.getKey());continue;
                }
            }
        }
    }
    public static int capacity(long level) {return 1+(int)(Math.clamp(level-20,0,80)*97/80);}
    public static List<AmberCrystalBlockEntity> create(ServerPlayer player,Vec3 origin,PathShapeParameter shape,int requested) {
        if(!valid(player,BlockPos.containing(origin)))return List.of();
        int used=(int)ACTIVE.getOrDefault(player.serverLevel(),Map.of()).values().stream()
            .filter(crystal -> player.getUUID().equals(crystal.owner) && live(player.serverLevel(),crystal)).count();
        int count=Math.min(Math.max(0,requested),capacity(PathData.getLevel(player,SrpsPaths.PRESERVATION))-used);
        var created=new ArrayList<AmberCrystalBlockEntity>();var center=BlockPos.containing(origin);
        if(count<1)return List.of();
        for(var offset:shape.offsets(count)) {
            var pos=center.offset(offset);
            if(!placeable(player,pos))continue;
            var crystal=place(player,pos);if(crystal!=null)created.add(crystal);
        }
        return List.copyOf(created);
    }
    private static AmberCrystalBlockEntity place(ServerPlayer player,BlockPos pos) {
        var level=player.serverLevel();if(!level.setBlock(pos,SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState(),3))return null;
        if(!(level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal))return null;
        crystal.owner=player.getUUID();crystal.expires=level.getGameTime()+60;
        crystal.setChanged();register(level,crystal);return crystal;
    }
    public static boolean valid(ServerPlayer player,BlockPos pos) {
        return pos.getCenter().distanceToSqr(player.position())<=32*32 && !player.level().isOutsideBuildHeight(pos)
            && player.serverLevel().hasChunkAt(pos) && player.serverLevel().getWorldBorder().isWithinBounds(pos);
    }
    public static boolean placeable(ServerPlayer player,BlockPos pos) {
        if(!valid(player,pos))return false;
        var state=player.level().getBlockState(pos);
        return state.isAir()
            && player.level().getEntitiesOfClass(LivingEntity.class,new AABB(pos)).isEmpty();
    }
}
