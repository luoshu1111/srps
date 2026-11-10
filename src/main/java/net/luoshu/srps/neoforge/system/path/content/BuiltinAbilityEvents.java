package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

// 将内置伤害、移动和血量事件送入通用触发入口。
@EventBusSubscriber(modid="srps")
public final class BuiltinAbilityEvents {
    private BuiltinAbilityEvents() {}
    @SubscribeEvent public static void damage(LivingDamageEvent.Post event) {
        if(PathAbilityEffects.isSecondary() || event.getNewDamage()<=0)return;
        if(event.getSource().getEntity() instanceof ServerPlayer player && player!=event.getEntity())
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,event.getEntity(),event.getNewDamage());
        if(event.getEntity() instanceof ServerPlayer player)
            PathAbilityExecution.trigger(player,SrpsTriggers.HURT,event.getSource().getEntity(),event.getNewDamage());
    }

    public static void healthChanged(ServerPlayer player,float before,float after) {
        if(player.connection==null)return;
        PathAbilityExecution.trigger(player,SrpsTriggers.HEALTH_CHANGE,player,(double)after-before);
    }
    public static void move(ServerPlayer player,PathAbilityMovement.Sample movement) {
        PathAbilityExecution.trigger(player,SrpsTriggers.MOVE,null,movement.distance(),movement);
    }
}
