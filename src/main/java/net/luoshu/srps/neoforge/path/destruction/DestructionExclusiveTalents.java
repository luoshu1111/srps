package net.luoshu.srps.neoforge.path.destruction;

import net.luoshu.srps.neoforge.path.general.talent.AffixType;
import net.luoshu.srps.neoforge.path.general.talent.ExclusiveTalents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

// 毁灭根据实际掉血反击，并以共享保护阻断反伤和治疗的递归。
// @EventBusSubscriber(modid="srps")
public final class DestructionExclusiveTalents {
    private DestructionExclusiveTalents() {}
    @SubscribeEvent public static void damaged(LivingDamageEvent.Post event) {
        if(ExclusiveTalents.isSecondary() || !(event.getNewDamage()>0) || !Float.isFinite(event.getNewDamage())
            || !(event.getEntity() instanceof ServerPlayer player))return;
        var attacker=event.getSource().getEntity();
        int thorns=ExclusiveTalents.level(player,AffixType.THORNS);
        if(thorns>0 && attacker!=null && attacker!=player && attacker.isAlive())
            reflect(player,attacker,event.getNewDamage()*.1f*thorns);
        int spread=ExclusiveTalents.level(player,AffixType.THORNS_SPREAD);
        if(spread>0) {
            double radius=spread*3;
            for(var target:player.serverLevel().getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(radius),
                target -> target!=player && target.isAlive() && player.distanceToSqr(target)<=radius*radius
                    && !player.isAlliedTo(target) && !(target instanceof TamableAnimal pet && pet.isOwnedBy(player))
                    && (target==attacker || target instanceof Enemy)))
                reflect(player,target,event.getNewDamage()*.05f*spread);
        }
        int healing=ExclusiveTalents.level(player,AffixType.DESTRUCTION_HEAL);
        if(healing>0 && player.isAlive() && player.getHealth()<player.getMaxHealth() && player.getRandom().nextFloat()<.2f*healing) {
            float amount=Math.min(player.getMaxHealth()-player.getHealth(),player.getMaxHealth()*.05f*healing);
            if(ExclusiveTalents.spend(player,amount*.5))ExclusiveTalents.secondary(() -> player.heal(amount));
        }
    }
    private static void reflect(ServerPlayer player,Entity target,float amount) {
        if(ExclusiveTalents.spend(player,amount*.5))ExclusiveTalents.secondary(() -> target.hurt(player.damageSources().thorns(player),amount));
    }
}
