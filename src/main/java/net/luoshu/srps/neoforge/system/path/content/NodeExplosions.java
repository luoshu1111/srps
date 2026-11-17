package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;

@EventBusSubscriber(modid="srps")
public final class NodeExplosions {
    private NodeExplosions() {}
    private static final ThreadLocal<Active> ACTIVE=new ThreadLocal<>();
    private static final class Active {
        private final ServerPlayer player;
        private final PathDirectionParameter direction;
        private net.minecraft.world.level.Explosion explosion;
        Active(ServerPlayer player,PathDirectionParameter direction) {
            this.player=player;this.direction=direction;
        }
    }
    public static boolean apply(ServerPlayer player,ExplosionNode.Settings settings,PathAbilityExecution.Frame input) {
        var level=player.serverLevel();
        var position=input.position();
        if(position!=null && position.dimension().isPresent() && !position.dimension().get().equals(level.dimension()))return false;
        var center=position==null?player.position():position.pos();
        var block=BlockPos.containing(center);
        if(!level.isInWorldBounds(block) || !level.getWorldBorder().isWithinBounds(block) || !level.hasChunkAt(block))return false;
        if(settings.tier()<1 || settings.tier()>6 || settings.mode()==null)return false;
        Entity direct=settings.mode()==ExplosionNode.Mode.TNT?new PrimedTnt(level,center.x,center.y,center.z,player):null;
        var previous=ACTIVE.get();
        ACTIVE.set(new Active(player,input.hasDirection()?input.motionDirection():null));
        try {
            PathAbilityEffects.secondary(() -> level.explode(direct,player.damageSources().explosion(direct,player),null,
                center.x,center.y,center.z,settings.tier(),false,settings.mode().interaction()));
        } finally {if(previous==null)ACTIVE.remove();else ACTIVE.set(previous);}
        return true;
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void start(ExplosionEvent.Start event) {
        var active=ACTIVE.get();
        if(active!=null && active.explosion==null)active.explosion=event.getExplosion();
    }
    @SubscribeEvent public static void filterTargets(ExplosionEvent.Detonate event) {
        var source=ACTIVE.get();
        if(source==null || source.explosion!=event.getExplosion())return;
        event.getAffectedEntities().removeIf(target -> !canHarm(source.player,target));
    }
    private static boolean canHarm(ServerPlayer player,Entity target) {
        if(target instanceof LivingEntity living)return PathAbilityExecution.canHarm(player,living);
        return target.isAlive() && !target.isSpectator() && !target.isInvulnerable() && target.level()==player.level()
            && !player.isAlliedTo(target) && !target.isAlliedTo(player);
    }
    @SubscribeEvent public static void directKnockback(ExplosionKnockbackEvent event) {
        var source=ACTIVE.get();
        if(source!=null && source.explosion==event.getExplosion() && source.direction!=null)
            event.setKnockbackVelocity(source.direction.resolve(event.getAffectedEntity().position()).normalize().scale(event.getKnockbackVelocity().length()));
    }
}
