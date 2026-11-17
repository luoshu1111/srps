package net.luoshu.srps.neoforge.system.path.content;

import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;

public final class TeleportEntities {
    private TeleportEntities() {}
    public static PathAbilityExecution.Frame apply(ServerPlayer player,PathAbilityExecution.Frame input,PathPositionParameter destination) {
        var origin=player.serverLevel();
        var moved=new ArrayList<Entity>();
        var permitted=new ArrayList<Entity>();
        for(var entity:input.targets().isEmpty()?List.of(player):input.targets()) {
            if(!entity.isAlive() || entity.isSpectator() || entity.level()!=origin)continue;
            if(entity!=player && (entity instanceof LivingEntity living?!PathAbilityExecution.canHarm(player,living):entity.isInvulnerable() || entity.isAlliedTo(player) || player.isAlliedTo(entity)))continue;
            permitted.add(entity);
        }
        for(var entity:permitted) {
            var target=destination==null?new PathPositionParameter(entity.position(),Optional.of(entity)):destination;
            var level=player.getServer().getLevel(target.dimension().orElse(origin.dimension()));
            var pos=target.pos();
            if(level==null || !level.getWorldBorder().isWithinBounds(BlockPos.containing(pos)) || pos.y<level.getMinBuildHeight() || pos.y>=level.getMaxBuildHeight())continue;
            level.getChunkAt(BlockPos.containing(pos));
            if(!level.noCollision(entity,entity.getBoundingBox().move(pos.subtract(entity.position()))))continue;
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
}
