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
import net.minecraft.nbt.CompoundTag;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;

@net.neoforged.fml.common.EventBusSubscriber(modid="srps")
public final class AmberCrystals {
    private static final Map<ServerLevel,Map<UUID,AmberCrystalBlockEntity>> ACTIVE=new WeakHashMap<>();
    private static final Map<ServerLevel,Map<UUID,TransfiguredBlockEntity>> ENTITIES=new WeakHashMap<>();
    private static final Map<AmberCrystalBlockEntity,UUID> REGISTERED=new WeakHashMap<>();
    private AmberCrystals() {}
    @net.neoforged.bus.api.SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void death(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        var victim=event.getEntity();
        if(!event.getSource().is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)
            || event.getSource().getEntity()!=null || !(victim.level() instanceof ServerLevel level) || victim.noPhysics)return;
        double width=victim.getBbWidth()*0.8F;
        var eyes=AABB.ofSize(victim.getEyePosition(),width,1.0E-6,width);
        for(var pos:BlockPos.betweenClosed(net.minecraft.util.Mth.floor(eyes.minX),net.minecraft.util.Mth.floor(eyes.minY),net.minecraft.util.Mth.floor(eyes.minZ),
            net.minecraft.util.Mth.floor(eyes.maxX),net.minecraft.util.Mth.floor(eyes.maxY),net.minecraft.util.Mth.floor(eyes.maxZ))) {
            if(!(level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal) || crystal.owner==null)continue;
            var state=crystal.getBlockState();
            if(!state.isSuffocating(level,pos) || !net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                state.getCollisionShape(level,pos).move(pos.getX(),pos.getY(),pos.getZ()),
                net.minecraft.world.phys.shapes.Shapes.create(eyes),net.minecraft.world.phys.shapes.BooleanOp.AND))continue;
            if(level.getPlayerByUUID(crystal.owner) instanceof ServerPlayer owner) {
                victim.setLastHurtByPlayer(owner);return;
            }
        }
    }
    public static void register(ServerLevel level,AmberCrystalBlockEntity crystal) {
        if(crystal.isRemoved() || level.getBlockEntity(crystal.getBlockPos())!=crystal)return;
        if(crystal.retained && crystal.expires==Long.MAX_VALUE && crystal.algorithm.isEmpty())return;
        var active=ACTIVE.computeIfAbsent(level,key -> new HashMap<>());
        var previous=REGISTERED.put(crystal,crystal.id);
        if(previous!=null && !previous.equals(crystal.id))active.remove(previous,crystal);
        active.put(crystal.id,crystal);
    }
    private static boolean live(ServerLevel level,AmberCrystalBlockEntity crystal) {
        return !crystal.isRemoved() && level.hasChunkAt(crystal.getBlockPos()) && level.getBlockEntity(crystal.getBlockPos())==crystal
            && crystal.expires>level.getGameTime();
    }
    @net.neoforged.bus.api.SubscribeEvent
    public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {ACTIVE.clear();ENTITIES.clear();REGISTERED.clear();AmberCrystalGrowth.clear();}
    @net.neoforged.bus.api.SubscribeEvent
    public static void joined(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if(event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof TransfiguredBlockEntity entity
            && entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()) && entity.blockData!=null && entity.blockData.hasUUID("crystal_id"))
            ENTITIES.computeIfAbsent(level,key -> new HashMap<>()).put(entity.blockData.getUUID("crystal_id"),entity);
    }
    @net.neoforged.bus.api.SubscribeEvent
    public static void left(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if(event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof TransfiguredBlockEntity entity
            && entity.blockData!=null && entity.blockData.hasUUID("crystal_id")) {
            var entries=ENTITIES.get(level);if(entries!=null)entries.remove(entity.blockData.getUUID("crystal_id"),entity);
        }
    }
    @net.neoforged.bus.api.SubscribeEvent
    public static void unloaded(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
        ACTIVE.remove(event.getLevel());ENTITIES.remove(event.getLevel());AmberCrystalGrowth.unload(event.getLevel());
    }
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
                    if(crystal.retained) {
                        crystal.expires=Long.MAX_VALUE;crystal.growth=new CompoundTag();crystal.algorithm=new CompoundTag();crystal.setChanged();
                    } else level.removeBlock(pos,false);
                    active.remove(entry.getKey());continue;
                }
            }
        }
        var levels=new HashSet<>(ACTIVE.keySet());levels.addAll(ENTITIES.keySet());
        for(var level:levels)AmberCrystalGrowth.tick(level,members(level));
    }
    public static int capacity(long level) {return 1+(int)(Math.clamp(level-20,0,80)*97/80);}
    public static List<AmberCrystalBlockEntity> create(ServerPlayer player,Vec3 origin,PathShapeParameter shape,int requested) {
        return create(player,origin,shape,requested,3);
    }
    public static List<AmberCrystalBlockEntity> create(ServerPlayer player,Vec3 origin,PathShapeParameter shape,int requested,double seconds) {
        long ticks=TransfiguredBlocks.durationTicks(seconds);if(ticks==0)return List.of();
        long now=player.level().getGameTime(),expires=ticks>Long.MAX_VALUE-now?Long.MAX_VALUE:now+ticks;
        if(!valid(player,BlockPos.containing(origin)))return List.of();
        int capacity=capacity(PathData.getLevel(player,SrpsPaths.PRESERVATION));
        int planned=Math.min(Math.max(0,requested),capacity);
        int count=planned;
        var created=new ArrayList<AmberCrystalBlockEntity>();var center=BlockPos.containing(origin);
        if(count<1)return List.of();
        var batch=UUID.randomUUID();
        for(var offset:shape.offsets(planned)) {
            if(created.size()>=count)break;
            var pos=center.offset(offset);
            if(!placeable(player,pos))continue;
            var crystal=place(player,pos,expires);
            if(crystal!=null) {
                crystal.algorithm=AmberCrystalGrowth.algorithm(batch,shape,planned,0,offset);crystal.setChanged();created.add(crystal);
            }
        }
        return List.copyOf(created);
    }
    private static AmberCrystalBlockEntity place(ServerPlayer player,BlockPos pos,long expires) {
        var level=player.serverLevel();if(!level.setBlock(pos,SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState(),3))return null;
        if(!(level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal))return null;
        crystal.owner=player.getUUID();crystal.expires=expires;
        crystal.setChanged();register(level,crystal);return crystal;
    }
    static List<AmberCrystalGrowth.Member> members(ServerLevel level) {
        var members=new ArrayList<AmberCrystalGrowth.Member>();
        for(var crystal:ACTIVE.getOrDefault(level,Map.of()).values())if(live(level,crystal))members.add(new AmberCrystalGrowth.Member(crystal,null));
        for(var entity:ENTITIES.getOrDefault(level,Map.of()).values())
            if(entity.isAlive() && entity.blockData!=null && entity.blockData.getLong("expires")>level.getGameTime())members.add(new AmberCrystalGrowth.Member(null,entity));
        return members;
    }
    public static List<UUID> startGrowth(ServerPlayer player,List<UUID> ids,int waves) {
        return AmberCrystalGrowth.start(player,members(player.serverLevel()),ids,waves);
    }
    public static long growthDeadline(ServerPlayer player,List<UUID> ids) {
        var requested=new HashSet<>(ids);
        return members(player.serverLevel()).stream().filter(member -> requested.contains(member.id())).mapToLong(AmberCrystalGrowth.Member::expires).min().orElse(player.level().getGameTime());
    }
    public static void followGrowth(ServerPlayer player,List<UUID> ids,PathAbilityExecution.Frame input,java.util.function.Supplier<PathAbilityExecution.Continuation> continuation) {
        AmberCrystalGrowth.follow(player,members(player.serverLevel()),ids,input,continuation);
    }
    public static boolean valid(ServerPlayer player,BlockPos pos) {
        return pos.getCenter().distanceToSqr(player.position())<=32*32 && !player.level().isOutsideBuildHeight(pos)
            && player.serverLevel().hasChunkAt(pos) && player.serverLevel().getWorldBorder().isWithinBounds(pos);
    }
    public static boolean placeable(ServerPlayer player,BlockPos pos) {
        if(!valid(player,pos) || player.isSpectator() || !player.mayBuild() || !player.serverLevel().mayInteract(player,pos))return false;
        var state=player.level().getBlockState(pos);
        return state.isAir()
            && player.level().getEntitiesOfClass(LivingEntity.class,new AABB(pos)).isEmpty();
    }
}
