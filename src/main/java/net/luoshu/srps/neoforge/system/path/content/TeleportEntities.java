package net.luoshu.srps.neoforge.system.path.content;

import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCoating;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class TeleportEntities {
    private TeleportEntities() {}
    public static PathAbilityExecution.Frame apply(ServerPlayer player,PathAbilityExecution.Frame input,PathPositionParameter destination) {
        return apply(player,input,destination,false);
    }
    static PathAbilityExecution.Frame apply(ServerPlayer player,PathAbilityExecution.Frame input,PathPositionParameter destination,boolean waystone) {
        var origin=player.serverLevel();
        var level=destination==null?origin:origin.getServer().getLevel(destination.dimension().orElse(origin.dimension()));
        if(level==null)return null;
        var moved=new ArrayList<Entity>();
        var permitted=new ArrayList<Entity>();
        for(var entity:input.hasTargets()?input.targets():List.of(player)) {
            if(!entity.isAlive() || entity.isSpectator() || entity.level()!=origin)continue;
            if(entity!=player && (entity instanceof LivingEntity living?!PathAbilityExecution.canHarm(player,living):entity.isInvulnerable() || entity.isAlliedTo(player) || player.isAlliedTo(entity)))continue;
            permitted.add(entity);
        }
        var landings=waystone?new WaystoneLandings(permitted.size()):null;
        for(var entity:permitted) {
            var target=destination==null?entity.position():destination.pos();
            var pos=landings==null?target:landings.find(level,entity,target);
            if(pos==null || AmberCoating.blocksDestination(entity,pos.x,pos.y,pos.z) || landings==null && !fits(level,entity,pos))continue;
            PathAbilityEffects.secondary(() -> {
                entity.stopRiding();
                Entity result;
                if(entity.level()==level) {
                    entity.teleportTo(pos.x,pos.y,pos.z);result=entity;
                } else result=entity.changeDimension(new DimensionTransition(level,pos,Vec3.ZERO,entity.getYRot(),entity.getXRot(),DimensionTransition.DO_NOTHING));
                if(result!=null) {result.setDeltaMovement(Vec3.ZERO);result.fallDistance=0;moved.add(result);}
            });
        }
        if(moved.isEmpty())return null;
        var first=moved.getFirst();
        return input.withTargets(moved).withPosition(new PathPositionParameter(first.position(),Optional.of(first)));
    }

    private static boolean fits(ServerLevel level,Entity entity,Vec3 pos) {
        var cell=BlockPos.containing(pos);
        if(!level.isInWorldBounds(cell) || !level.getWorldBorder().isWithinBounds(cell))return false;
        level.getChunkAt(cell);
        return level.noCollision(entity,entity.getBoundingBox().move(pos.subtract(entity.position())));
    }

    private static final class WaystoneLandings {
        private final Iterable<BlockPos> offsets;
        private final Map<AABB,Iterator<BlockPos>> searches=new HashMap<>();

        WaystoneLandings(int count) {
            int radius=Math.max(4,(int)Math.ceil(Math.sqrt(count))+1);
            int height=Math.max(2,(int)Math.ceil(Math.cbrt(count)));
            offsets=BlockPos.withinManhattan(BlockPos.ZERO,radius,height,radius);
        }

        Vec3 find(ServerLevel level,Entity entity,Vec3 destination) {
            var shape=entity.getBoundingBox().move(entity.position().scale(-1));
            var candidates=searches.computeIfAbsent(shape,key -> offsets.iterator());
            while(candidates.hasNext()) {
                var offset=candidates.next();
                var pos=destination.add(offset.getX(),offset.getY(),offset.getZ());
                var box=shape.move(pos);
                if(!fits(level,entity,pos) || !level.getEntities(entity,box,other -> other.isAlive() && !other.isSpectator()).isEmpty())continue;
                if(offset.equals(BlockPos.ZERO) || !level.noCollision(entity,box.move(0,-1,0)))return pos;
            }
            return null;
        }
    }
}
