package net.luoshu.srps.neoforge.system.path.preservation;

import java.util.*;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.*;
import net.minecraft.nbt.CompoundTag;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;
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
    static long wallDeadline(long now, long expires, int seconds, int bonus) {
        if (expires <= now || expires >= now + 200) return expires;
        return Math.min(now + 200, Math.max(now + 20L * seconds, expires + 20L * bonus));
    }
    public static void extendWall(ServerLevel level, BlockPos origin, int seconds, int bonus) {
        long now = level.getGameTime();
        var carried = new HashMap<BlockPos,List<TransfiguredBlockEntity>>();
        for (var entity : ENTITIES.getOrDefault(level,Map.of()).values()) {
            if (entity.isAlive() && entity.blockData != null && entity.blockData.getLong("expires") > now)
                carried.computeIfAbsent(entity.blockPosition(), k -> new ArrayList<>()).add(entity);
        }
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(origin);
        seen.add(origin);
        while (!queue.isEmpty()) {
            var pos = queue.remove();
            if (!level.hasChunkAt(pos)) continue;
            boolean amber = false;
            if (level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal && crystal.expires > now) {
                amber = true;
                long deadline = wallDeadline(now, crystal.expires, seconds, bonus);
                if (deadline != crystal.expires) {crystal.expires = deadline; crystal.setChanged();}
            } else if (level.getBlockState(pos).is(SrpsBlocks.SETTLED_AMBER.get())) {
                amber = SettledAmber.extendWallCell(level, pos, now, seconds, bonus);
            }
            for (var entity : carried.getOrDefault(pos,List.of())) {
                amber = true;
                TransfiguredBlocks.refreshAmber(entity, now, wallDeadline(now, entity.blockData.getLong("expires"), seconds, bonus));
            }
            if (!amber) continue;
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
                var next = pos.offset(x,y,z);
                if (seen.add(next)) queue.add(next);
            }
        }
    }
    public static void refreshNearby(ServerLevel level, BlockPos center, int radius, int seconds) {
        long now = level.getGameTime();
        long deadline = now + 20L * seconds;
        double rangeSquared = (double)radius * radius;
        for (int x = (center.getX()-radius)>>4; x <= (center.getX()+radius)>>4; x++) {
            for (int z = (center.getZ()-radius)>>4; z <= (center.getZ()+radius)>>4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x,z);
                if (chunk == null) continue;
                for (var block : chunk.getBlockEntities().values()) {
                    if (block instanceof AmberCrystalBlockEntity crystal && center.distSqr(crystal.getBlockPos()) <= rangeSquared
                        && crystal.expires > now && crystal.expires < deadline) {
                        crystal.expires = deadline;
                        crystal.setChanged();
                    }
                }
                SettledAmber.wakeForRefresh(level, chunk, center, rangeSquared, now, deadline);
            }
        }
        for (var entity : level.getEntitiesOfClass(TransfiguredBlockEntity.class, new AABB(center).inflate(radius))) {
            if (center.distSqr(entity.blockPosition()) <= rangeSquared)
                TransfiguredBlocks.refreshAmber(entity, now, deadline);
        }
    }
    public static List<AmberCrystalBlockEntity> create(ServerPlayer player,Vec3 origin,PathShapeParameter shape,int requested) {
        return create(player,origin,shape,requested,3);
    }
    public static List<AmberCrystalBlockEntity> create(ServerPlayer player,Vec3 origin,PathShapeParameter shape,int requested,double seconds) {
        return create(player,origin,shape,requested,seconds,Set.of(),null);
    }
    public static List<AmberCrystalBlockEntity> create(ServerPlayer player,Vec3 origin,PathShapeParameter shape,int requested,double seconds,Set<UUID> replaceable,PathBlockParameter.Generation generation) {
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
            var level=player.serverLevel();
            if(generation!=null && !replaceable.isEmpty() && valid(player,pos) && TransfiguredBlocks.accessible(player,pos)
                && level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity old && replaceable.contains(old.id)
                && player.getUUID().equals(old.owner) && level.getEntitiesOfClass(LivingEntity.class,new AABB(pos)).isEmpty()) {
                generation.onUse(() -> {
                    if(!TransfiguredBlocks.accessible(player,pos) || level.getBlockEntity(pos)!=old)return;
                    old.expires=expires;old.grown=false;old.retained=false;old.growth=new CompoundTag();
                    old.algorithm=AmberCrystalGrowth.algorithm(batch,shape,planned,0,offset);
                    old.setChanged();register(level,old);
                });
                created.add(old);
            } else if(placeable(player,pos)) {
                var crystal=place(player,pos,expires);
                if(crystal!=null) {
                    crystal.algorithm=AmberCrystalGrowth.algorithm(batch,shape,planned,0,offset);crystal.setChanged();created.add(crystal);
                }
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
    public static TransfiguredBlockEntity selectedEntity(ServerPlayer player,UUID id) {
        var mobile=ENTITIES.getOrDefault(player.serverLevel(),Map.of()).get(id);
        return mobile!=null && mobile.isAlive() && mobile.blockData!=null && mobile.blockData.hasUUID("owner")
            && player.getUUID().equals(mobile.blockData.getUUID("owner")) ? mobile : null;
    }
    public static AmberCrystalBlockEntity selectedBlock(ServerPlayer player,BlockPos pos,UUID id) {
        var level=player.serverLevel();
        var solid=ACTIVE.getOrDefault(level,Map.of()).get(id);
        if(solid!=null && !solid.isRemoved() && id.equals(solid.id))pos=solid.getBlockPos();
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal
            && id.equals(crystal.id) && player.getUUID().equals(crystal.owner) ? crystal : null;
    }
    public static void removeSelected(ServerPlayer player,BlockPos pos,UUID id) {
        var mobile=selectedEntity(player,id);
        if(mobile!=null && TransfiguredBlocks.accessible(player,mobile.blockPosition())) {
            mobile.discard();
            return;
        }
        var crystal=selectedBlock(player,pos,id);
        if(crystal!=null && TransfiguredBlocks.accessible(player,crystal.getBlockPos()))player.serverLevel().removeBlock(crystal.getBlockPos(),false);
    }
    static List<AmberCrystalGrowth.Member> members(ServerLevel level) {
        var members=new ArrayList<AmberCrystalGrowth.Member>();
        for(var crystal:ACTIVE.getOrDefault(level,Map.of()).values())if(live(level,crystal))members.add(new AmberCrystalGrowth.Member(crystal,null));
        for(var entity:ENTITIES.getOrDefault(level,Map.of()).values())
            if(entity.isAlive() && entity.blockData!=null && entity.blockData.getLong("expires")>level.getGameTime())members.add(new AmberCrystalGrowth.Member(null,entity));
        return members;
    }
    public static List<UUID> startGrowth(ServerPlayer player,List<UUID> ids,int waves) {
        return startGrowth(player, ids, waves, AmberCrystalGrowth.Mode.ALGORITHM);
    }
    public static List<UUID> startGrowth(ServerPlayer player,List<UUID> ids,int waves,AmberCrystalGrowth.Mode mode) {
        return AmberCrystalGrowth.start(player,members(player.serverLevel()),ids,waves,mode);
    }
    public static long growthDeadline(ServerPlayer player,List<UUID> ids) {
        var requested=new HashSet<>(ids);
        return members(player.serverLevel()).stream().filter(member -> requested.contains(member.id())).mapToLong(AmberCrystalGrowth.Member::expires).min().orElse(player.level().getGameTime());
    }
    public static void followGrowth(ServerPlayer player,List<UUID> ids,PathAbilityExecution.Frame input,Supplier<PathAbilityExecution.Continuation> continuation) {
        AmberCrystalGrowth.follow(player,members(player.serverLevel()),ids,input,continuation);
    }
    public static boolean valid(ServerPlayer player,BlockPos pos) {
        return !player.level().isOutsideBuildHeight(pos)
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
