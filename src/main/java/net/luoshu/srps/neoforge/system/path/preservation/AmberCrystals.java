package net.luoshu.srps.neoforge.system.path.preservation;

import java.util.*;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.entity.misc.AmberCrystalEntity;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.nbt.CompoundTag;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import java.util.function.Supplier;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="srps")
public final class AmberCrystals {
    private static final Map<ServerLevel,Map<UUID,AmberCrystalBlockEntity>> ACTIVE=new WeakHashMap<>();
    private static final Map<ServerLevel,Map<UUID,TransfiguredBlockEntity>> ENTITIES=new WeakHashMap<>();
    private static final Map<AmberCrystalBlockEntity,UUID> REGISTERED=new WeakHashMap<>();
    private AmberCrystals() {}
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void death(LivingDeathEvent event) {
        var victim=event.getEntity();
        if(!event.getSource().is(DamageTypes.IN_WALL)
            || event.getSource().getEntity()!=null || !(victim.level() instanceof ServerLevel level) || victim.noPhysics)return;
        var formation=AmberCrystalEntity.enclosingEyes(victim);
        if(formation!=null && level.getPlayerByUUID(formation.owner()) instanceof ServerPlayer owner) {
            victim.setLastHurtByPlayer(owner);return;
        }
        double width=victim.getBbWidth()*0.8F;
        var eyes=AABB.ofSize(victim.getEyePosition(),width,1.0E-6,width);
        for(var pos:BlockPos.betweenClosed(Mth.floor(eyes.minX),Mth.floor(eyes.minY),Mth.floor(eyes.minZ),
            Mth.floor(eyes.maxX),Mth.floor(eyes.maxY),Mth.floor(eyes.maxZ))) {
            if(!(level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal) || crystal.owner==null)continue;
            var state=crystal.getBlockState();
            if(!state.isSuffocating(level,pos) || !Shapes.joinIsNotEmpty(
                state.getCollisionShape(level,pos).move(pos.getX(),pos.getY(),pos.getZ()),
                Shapes.create(eyes),BooleanOp.AND))continue;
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
        AmberCrystalGrowth.loaded(level,crystal.growth);
    }
    private static boolean live(ServerLevel level,AmberCrystalBlockEntity crystal) {
        return !crystal.isRemoved() && level.hasChunkAt(crystal.getBlockPos()) && level.getBlockEntity(crystal.getBlockPos())==crystal
            && crystal.expires>level.getGameTime();
    }
    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {ACTIVE.clear();ENTITIES.clear();REGISTERED.clear();AmberCrystalGrowth.clear();}
    @SubscribeEvent
    public static void joined(EntityJoinLevelEvent event) {
        if(event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof TransfiguredBlockEntity entity
            && entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()) && entity.blockData!=null && entity.blockData.hasUUID("crystal_id")) {
            ENTITIES.computeIfAbsent(level,key -> new HashMap<>()).put(entity.blockData.getUUID("crystal_id"),entity);
            AmberCrystalGrowth.loaded(level,entity.blockData.getCompound("growth"));
        }
    }
    @SubscribeEvent
    public static void left(EntityLeaveLevelEvent event) {
        if(event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof TransfiguredBlockEntity entity
            && entity.blockData!=null && entity.blockData.hasUUID("crystal_id")) {
            var entries=ENTITIES.get(level);if(entries!=null)entries.remove(entity.blockData.getUUID("crystal_id"),entity);
        }
    }
    @SubscribeEvent
    public static void unloaded(LevelEvent.Unload event) {
        ACTIVE.remove(event.getLevel());ENTITIES.remove(event.getLevel());AmberCrystalGrowth.unload(event.getLevel());
    }
    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        for(var levelEntry:new ArrayList<>(ACTIVE.entrySet())) {
            var level=levelEntry.getKey();var active=levelEntry.getValue();
            for(var entry:new ArrayList<>(active.entrySet())) {
                var crystal=entry.getValue();var pos=crystal.getBlockPos();
                if(!level.hasChunkAt(pos)) {active.remove(entry.getKey());continue;}
                if(crystal.isRemoved() || level.getBlockEntity(pos)!=crystal) {active.remove(entry.getKey());continue;}
                if(crystal.retained && crystal.expires==Long.MAX_VALUE && crystal.algorithm.isEmpty()) {
                    active.remove(entry.getKey());continue;
                }
                var player=crystal.owner==null?null:level.getPlayerByUUID(crystal.owner);
                if(crystal.expires<=level.getGameTime() || !(player instanceof ServerPlayer owner) || !player.isAlive()) {
                    if(crystal.retained) {
                        crystal.expires=Long.MAX_VALUE;crystal.growth=new CompoundTag();crystal.algorithm=new CompoundTag();crystal.setChanged();
                    } else level.removeBlock(pos,false);
                    active.remove(entry.getKey());continue;
                }
            }
        }
        for(var level:event.getServer().getAllLevels())AmberCrystalGrowth.tick(level);
    }
    public static int capacity(long level) {return 1+(int)(Math.clamp(level-20,0,80)*97/80);}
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
    public static void followGrowth(ServerPlayer player,List<UUID> ids,PathAbilityExecution.Frame input,Supplier<PathAbilityExecution.Continuation> continuation) {
        AmberCrystalGrowth.follow(player,members(player.serverLevel()),ids,input,continuation);
    }
    public static boolean valid(ServerPlayer player,BlockPos pos) {
        return pos.getCenter().distanceToSqr(player.position())<=32*32 && !player.level().isOutsideBuildHeight(pos)
            && player.serverLevel().hasChunkAt(pos) && player.serverLevel().getWorldBorder().isWithinBounds(pos);
    }
    public static boolean placeable(ServerPlayer player,BlockPos pos) {
        if(!valid(player,pos) || player.isSpectator() || !player.mayBuild() || !player.serverLevel().mayInteract(player,pos))return false;
        if(player.level().getBlockState(pos).is(SrpsBlocks.SETTLED_AMBER.get()))SettledAmber.wake(player.serverLevel(),pos);
        var state=player.level().getBlockState(pos);
        return state.isAir()
            && player.level().getEntitiesOfClass(LivingEntity.class,new AABB(pos)).isEmpty();
    }
}
