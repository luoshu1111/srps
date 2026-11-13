package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.network.PathMovementSync;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 合并已确认的运动，按需查询接触，并维护有时限的承托面。
@EventBusSubscriber(modid="srps")
public final class PathAbilityMovement {
    public record Segment(AABB box,Vec3 movement) {}
    public record Sample(Vec3 movement,double distance,List<Segment> segments) {
        public static final Sample EMPTY=new Sample(Vec3.ZERO,0,List.of());
        public Sample {segments=List.copyOf(segments);}
    }
    private record Support(UUID owner,PathType path,double height,long expires,int filters) {}
    private record SupportChange(LivingEntity target,Support support) {}
    private static final Map<ServerPlayer,Sample> PENDING=new WeakHashMap<>();
    private static final Map<ServerPlayer,Long> JUMPS=new WeakHashMap<>();
    private static final Map<Entity,Support> SUPPORTS=Collections.synchronizedMap(new WeakHashMap<>());
    private record Flight(UUID owner,PathType path,long expires) {}
    private static final Map<ServerPlayer,Flight> FLIGHT=new WeakHashMap<>();
    private static final Set<UUID> OWNERS=new HashSet<>();
    private static final Map<UUID,Set<Entity>> OWNED_SUPPORTS=new HashMap<>();
    private PathAbilityMovement() {}

    @SubscribeEvent public static void jump(net.neoforged.neoforge.event.entity.living.LivingEvent.LivingJumpEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)JUMPS.put(player,player.level().getGameTime());
    }
    public static boolean jumping(net.minecraft.world.entity.player.Player player) {
        if(!(player instanceof ServerPlayer server))return false;
        var started=JUMPS.get(server);
        if(started==null)return false;
        if(!player.isAlive() || player.isPassenger() || player.isInWaterOrBubble() || player.onClimbable()
            || player.getAbilities().flying || player.isFallFlying() || player.onGround() && started<player.level().getGameTime()) {
            JUMPS.remove(server);return false;
        }
        return true;
    }

    public static boolean finite(Vec3 vector) {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }
    public static void accepted(ServerPlayer player,Vec3 movement) {
        record(player,player.getBoundingBox().move(movement.scale(-1)),movement);
        var vehicle=player.getVehicle();
        if(vehicle!=null && vehicle.getControllingPassenger()==player)
            for(var passenger:vehicle.getIndirectPassengers())if(passenger instanceof ServerPlayer rider && rider!=player)
                record(rider,rider.getBoundingBox(),movement);
    }
    public static void record(ServerPlayer player,AABB origin,Vec3 movement) {
        if(!finite(movement) || movement.lengthSqr()<1e-10)return;
        if(PathType.enabledValues().stream().noneMatch(path -> SrpsTriggers.MOVE.available(path) && PathAbilitySources.eligible(player,path)
            && java.util.stream.IntStream.range(0,PathInterfaceGrowth.slotCount(player,path)).anyMatch(i -> PathAbilitySources.rule(player,path,i).trigger()==SrpsTriggers.MOVE)))return;
        var before=PENDING.getOrDefault(player,Sample.EMPTY);
        var segments=new ArrayList<>(before.segments());
        segments.add(new Segment(origin,movement));
        PENDING.put(player,new Sample(before.movement().add(movement),before.distance()+movement.length(),segments));
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        jumping(player);
        var sample=PENDING.remove(player);
        if(sample!=null && sample.distance()>1e-5)net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents.move(player,sample);
    }
    public static boolean intersects(Segment segment,AABB target) {
        var box=segment.box();
        var expanded=target.inflate(box.getXsize()/2,box.getYsize()/2,box.getZsize()/2);
        var start=box.getCenter();
        return expanded.contains(start) || expanded.clip(start,start.add(segment.movement())).isPresent();
    }
    public static boolean contact(Sample sample,LivingEntity target) {
        return sample.segments().stream().anyMatch(segment -> intersects(segment,target.getBoundingBox().inflate(.03)));
    }
    public static double waterSurface(LivingEntity target) {
        var box=target.getBoundingBox();double highest=Double.NaN;
        for(double x:new double[]{box.minX+.001,box.maxX-.001})for(double z:new double[]{box.minZ+.001,box.maxZ-.001}) {
            var pos=BlockPos.containing(x,box.minY-.1,z);
            if(!target.level().hasChunkAt(pos))continue;
            var fluid=target.level().getFluidState(pos);
            if(!fluid.is(FluidTags.WATER))continue;
            double height=pos.getY()+fluid.getHeight(target.level(),pos);
            if(height>=box.minY-.15 && height<=box.minY+.15)highest=Double.isNaN(highest)?height:Math.max(highest,height);
        }
        return highest;
    }
    public static boolean matchesEntity(Entity target,int mode,Sample sample) {
        if(mode==0)return sample.segments().stream().anyMatch(segment -> intersects(segment,target.getBoundingBox().inflate(.03)));
        if(mode==1)return target.isInWater();
        if(target instanceof LivingEntity living)return matches(living,mode,sample);
        var box=target.getBoundingBox();
        if(mode==3 || mode==4) {
            boolean ground=target.level().getBlockCollisions(target,new AABB(box.minX+.001,box.minY-.08,box.minZ+.001,box.maxX-.001,box.minY,box.maxZ-.001)).iterator().hasNext();
            return mode==3?ground:!ground;
        }
        if(mode==2) {
            for(double x:new double[]{box.minX+.001,box.maxX-.001})for(double z:new double[]{box.minZ+.001,box.maxZ-.001}) {
                var pos=BlockPos.containing(x,box.minY-.1,z);
                if(!target.level().hasChunkAt(pos))continue;
                var fluid=target.level().getFluidState(pos);
                double height=pos.getY()+fluid.getHeight(target.level(),pos);
                if(fluid.is(FluidTags.WATER) && height>=box.minY-.15 && height<=box.minY+.15)return true;
            }
        }
        return false;
    }
    public static boolean matches(LivingEntity target,int mode,Sample sample) {
        return switch(mode) {
            case 0 -> contact(sample,target);
            case 1 -> target.isInWater();
            case 2 -> Double.isFinite(waterSurface(target));
            case 3 -> ground(target);
            case 4 -> !ground(target);
            default -> false;
        };
    }
    private static boolean ground(LivingEntity target) {
        var box=target.getBoundingBox();
        var below=new AABB(box.minX+.001,box.minY-.08,box.minZ+.001,box.maxX-.001,box.minY,box.maxZ-.001);
        return target.level().getBlockCollisions(target,below).iterator().hasNext();
    }
    public static double support(ServerPlayer owner,List<LivingEntity> targets,double seconds,int filters) {
        return support(owner,targets,seconds,filters,SrpsPaths.TRAILBLAZE);
    }
    public static double support(ServerPlayer owner,List<LivingEntity> targets,double seconds,int filters,PathType path) {
        long now=owner.level().getGameTime(),until=now+Math.clamp(Math.round(seconds*20),1,200);
        var owned=OWNED_SUPPORTS.computeIfAbsent(owner.getUUID(),key -> new HashSet<>());
        owned.removeIf(entity -> {
            var support=SUPPORTS.get(entity);
            if(support==null || !support.owner().equals(owner.getUUID()))return true;
            if(!entity.isAlive() || support.expires()<=now) {SUPPORTS.remove(entity);return true;}
            return false;
        });
        long active=owned.size();
        var changes=new ArrayList<SupportChange>();double cost=0;
        // double energy=net.luoshu.srps.neoforge.system.path.general.data.PathData.getImaginaryEnergy(owner);
        for(var target:targets) {
            if(!canAffect(owner,target) || target.isPassenger() || target.isShiftKeyDown())continue;
            double height=(filters & (1<<2))!=0?waterSurface(target):target.getY();
            if(!Double.isFinite(height))continue;
            var old=SUPPORTS.get(target);boolean exists=old!=null && old.expires()>now;
            if(exists && !old.owner().equals(owner.getUUID()) || !exists && active>=64)continue;
            long added=until-(exists?old.expires():now);
            double extra=added*.005;
            // if(added<=0 || cost+extra>energy)continue;
            if(added<=0)continue;
            if(exists && (filters & (1<<2))==0 && target.getY()<=old.height()+.05)height=old.height();
            changes.add(new SupportChange(target,new Support(owner.getUUID(),path,height,until,filters)));cost+=extra;
            if(!exists)active++;
        }
        if(cost<=0 || !PathAbilityEffects.spend(owner,cost)) {if(owned.isEmpty())OWNED_SUPPORTS.remove(owner.getUUID());return 0;}
        for(var change:changes) {
            SUPPORTS.put(change.target(),change.support());owned.add(change.target());
            if(change.target() instanceof ServerPlayer receiver)PathMovementSync.send(receiver,change.support().height(),(int)(until-now),filters);
        }
        OWNERS.add(owner.getUUID());return cost/2;
    }
    public static Vec3 clipSupport(Entity entity,Vec3 movement) {
        var support=SUPPORTS.get(entity);
        if(support==null)return movement;
        if(support.expires()<=entity.level().getGameTime() || !entity.isAlive() || entity.isShiftKeyDown()
            || !(entity instanceof LivingEntity living) || !environment(living,support.filters())) {
            SUPPORTS.remove(entity);return movement;
        }
        double gap=support.height()-entity.getBoundingBox().minY;
        if(movement.y<0 && gap<=.15 && movement.y<gap) return new Vec3(movement.x,Math.min(0,gap),movement.z);
        return movement;
    }
    private static boolean environment(LivingEntity entity,int filters) {
        for(int mode=1;mode<=4;mode++)if((filters & (1<<mode))!=0 && !matches(entity,mode,Sample.EMPTY))return false;
        return true;
    }
    public static boolean canAffect(ServerPlayer owner,LivingEntity target) {
        return target.isAlive() && !target.isSpectator() && target.level()==owner.level()
            && (target==owner || PathAbilityExecution.canHarm(owner,target));
    }
    public static void flight(ServerPlayer owner,ServerPlayer player,PathType path) {FLIGHT.put(player,new Flight(owner.getUUID(),path,player.level().getGameTime()+5));OWNERS.add(owner.getUUID());}
    public static boolean authorizedFlight(ServerPlayer player) {
        var support=SUPPORTS.get(player);var flight=FLIGHT.get(player);
        return flight!=null && flight.expires()>player.level().getGameTime()
            || support!=null && support.expires()>player.level().getGameTime() && environment(player,support.filters()) && !player.isShiftKeyDown();
    }
    public static void clearOwned(ServerPlayer player) {
        PENDING.remove(player);
        clearOwned(player,null);
    }
    public static void clearOwned(ServerPlayer player,PathType path) {
        net.luoshu.srps.neoforge.system.path.content.PhasingEntities.clear(player,false,path);
        if(!OWNERS.contains(player.getUUID()))return;
        FLIGHT.values().removeIf(flight -> flight.owner().equals(player.getUUID()) && (path==null || flight.path()==path));
        var owned=OWNED_SUPPORTS.get(player.getUUID());
        if(owned!=null)owned.removeIf(target -> {
            var support=SUPPORTS.get(target);
            if(support==null || !support.owner().equals(player.getUUID()))return true;
            if(path==null || support.path()==path) {
                if(target instanceof ServerPlayer receiver)PathMovementSync.send(receiver,0,0,0);
                SUPPORTS.remove(target);return true;
            }
            return false;
        });
        if(owned!=null && owned.isEmpty())OWNED_SUPPORTS.remove(player.getUUID());
        if(!OWNED_SUPPORTS.containsKey(player.getUUID()) && FLIGHT.values().stream().noneMatch(flight -> flight.owner().equals(player.getUUID())))OWNERS.remove(player.getUUID());
    }
    public static void clear(ServerPlayer player) {
        net.luoshu.srps.neoforge.system.path.content.PhasingEntities.clear(player,true);
        clearOwned(player);FLIGHT.remove(player);JUMPS.remove(player);
        if(SUPPORTS.remove(player)!=null)PathMovementSync.send(player,0,0,0);
    }
    @SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)clear(player);
    }
    @SubscribeEvent public static void dimension(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)clear(player);
    }
    @SubscribeEvent public static void death(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)clear(player);
    }
    public static void clientSupport(Entity player,double height,int ticks,int filters) {
        if(ticks<=0)SUPPORTS.remove(player);
        else if(Double.isFinite(height))SUPPORTS.put(player,new Support(player.getUUID(),null,height,player.level().getGameTime()+Math.min(200,ticks),filters));
    }
}
