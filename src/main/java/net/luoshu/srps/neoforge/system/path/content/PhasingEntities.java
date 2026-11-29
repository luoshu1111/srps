package net.luoshu.srps.neoforge.system.path.content;

import java.util.*;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.SetMultimap;
import net.luoshu.srps.neoforge.network.PathMovementSync;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityExecution;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.luoshu.srps.neoforge.entity.misc.SectionContents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.minecraft.world.damagesource.DamageTypes;

@EventBusSubscriber(modid="srps")
public final class PhasingEntities {
    private record Phase(UUID owner,PathType path,long until) {}
    private static final Map<Entity,Phase> ACTIVE=Collections.synchronizedMap(new WeakHashMap<>());
    private static final SetMultimap<UUID,PathType> APPLIED_PATHS=HashMultimap.create();
    private PhasingEntities() {}
    public static boolean active(Entity entity) {
        var phase=ACTIVE.get(entity);
        return phase!=null && entity.isAlive() && phase.until()>entity.level().getGameTime();
    }
    public static void inherit(Entity source,Entity target) {
        var phase=ACTIVE.get(source);
        if(phase==null || !active(source) || !target.isAlive() || source.level()!=target.level())return;
        ACTIVE.put(target,phase);
        PathMovementSync.sendPhase(target,phase.until()-target.level().getGameTime());
    }
    public static Vec3 clipProtectedBlocks(Entity entity,AABB box,Vec3 movement) {
        var level=entity.level();
        var swept=box.expandTowards(movement);
        if(movement.lengthSqr()==0 || movement.lengthSqr()<=256 && !SectionContents.mayContain(level,swept,1,PhasingEntities::possiblyProtected))return movement;
        var shapes=new ArrayList<VoxelShape>();
        new BlockCollisions<VoxelShape>(level,entity,swept,false,
            (pos,shape) -> blocksPhasing(level.getBlockState(pos),level,pos)?shape:Shapes.empty())
            .forEachRemaining(shape -> {if(!shape.isEmpty())shapes.add(shape);});
        double x=movement.x,y=movement.y,z=movement.z;
        y=Shapes.collide(Direction.Axis.Y,box,shapes,y);box=box.move(0,y,0);
        boolean zFirst=Math.abs(x)<Math.abs(z);
        if(zFirst) {z=Shapes.collide(Direction.Axis.Z,box,shapes,z);box=box.move(0,0,z);}
        x=Shapes.collide(Direction.Axis.X,box,shapes,x);box=box.move(x,0,0);
        if(!zFirst)z=Shapes.collide(Direction.Axis.Z,box,shapes,z);
        return new Vec3(x,y,z);
    }
    private static boolean possiblyProtected(BlockState state) {
        return state.getClass()!=BlockState.class || blocksPhasing(state,EmptyBlockGetter.INSTANCE,BlockPos.ZERO);
    }
    public static boolean blocksPhasing(BlockState state,BlockGetter level,BlockPos pos) {
        return state.getDestroySpeed(level,pos)<0;
    }
    public static List<Entity> apply(ServerPlayer owner,List<Entity> targets,double seconds) {
        return apply(owner,targets,seconds,SrpsPaths.TRAILBLAZE);
    }
    public static List<Entity> apply(ServerPlayer owner,List<Entity> targets,double seconds,PathType path) {
        long ticks=TransfiguredBlocks.durationTicks(seconds),now=owner.level().getGameTime();
        if(ticks==0 || ticks>Long.MAX_VALUE-now)return List.of();
        var affected=new ArrayList<Entity>();
        for(var target:targets) {
            if(!target.isAlive() || target.isSpectator() || target.level()!=owner.level())continue;
            if(target!=owner && (target instanceof LivingEntity living?!PathAbilityExecution.canHarm(owner,living):
                target.isInvulnerable() || target.isAlliedTo(owner) || owner.isAlliedTo(target)))continue;
            var old=ACTIVE.get(target);
            long until=Math.max(now+ticks,old==null?0:old.until());
            ACTIVE.put(target,new Phase(owner.getUUID(),path,until));
            APPLIED_PATHS.put(owner.getUUID(),path);
            PathMovementSync.sendPhase(target,until-now);affected.add(target);
        }
        return List.copyOf(affected);
    }
    public static void client(Entity entity,long ticks) {
        if(ticks<=0)ACTIVE.remove(entity);
        else ACTIVE.put(entity,new Phase(entity.getUUID(),null,entity.level().getGameTime()+ticks));
    }
    public static void clear(ServerPlayer owner,boolean includeTarget) {
        clear(owner,includeTarget,null);
    }
    public static void clear(ServerPlayer owner,boolean includeTarget,PathType path) {
        boolean applied = path == null
            ? !APPLIED_PATHS.removeAll(owner.getUUID()).isEmpty()
            : APPLIED_PATHS.remove(owner.getUUID(),path);
        if(!applied && !includeTarget)return;
        var removed=new ArrayList<Entity>();
        synchronized(ACTIVE) {
            ACTIVE.entrySet().removeIf(entry -> {
                if(entry.getKey().level().isClientSide())return false;
                if(includeTarget && entry.getKey()==owner || entry.getValue().owner().equals(owner.getUUID()) && (path==null || entry.getValue().path()==path)) {removed.add(entry.getKey());return true;}
                return false;
            });
        }
        for(var target:removed)PathMovementSync.sendPhase(target,0);
    }
    @SubscribeEvent public static void tick(EntityTickEvent.Pre event) {
        var entity=event.getEntity();
        if(!ACTIVE.containsKey(entity))return;
        if(!active(entity)) {
            ACTIVE.remove(entity);
            if(!entity.level().isClientSide())PathMovementSync.sendPhase(entity,0);
        }
    }
    @SubscribeEvent public static void damage(LivingIncomingDamageEvent event) {
        if(active(event.getEntity()) && (event.getSource().is(DamageTypes.IN_WALL)
            || event.getSource().is(DamageTypes.CRAMMING)))event.setCanceled(true);
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        var target=event.getTarget();var phase=ACTIVE.get(target);
        if(event.getEntity() instanceof ServerPlayer player && phase!=null && active(target))
            PathMovementSync.sendPhaseTo(player,target,phase.until()-target.level().getGameTime());
    }
}
