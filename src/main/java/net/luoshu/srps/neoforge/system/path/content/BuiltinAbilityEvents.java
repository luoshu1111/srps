package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.server.level.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.*;
import java.util.*;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="srps")
public final class BuiltinAbilityEvents {
    private record BlockInteraction(PlayerInteractEvent.RightClickBlock event,
        List<BlockEvent.EntityPlaceEvent> placements) {}
    private static final List<BlockInteraction> INTERACTIONS=new ArrayList<>();
    private static final List<BlockEvent.EntityPlaceEvent> PLACEMENTS=new ArrayList<>();
    private BuiltinAbilityEvents() {}
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void interactBlock(PlayerInteractEvent.RightClickBlock event) {
        if(!PathAbilityEffects.isSecondary() && !event.isCanceled() && event.getHand()==InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer)
            INTERACTIONS.add(new BlockInteraction(event,new ArrayList<>()));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST,receiveCanceled=true)
    public static void placeBlock(BlockEvent.EntityPlaceEvent event) {
        if(PathAbilityEffects.isSecondary() || !(event.getEntity() instanceof ServerPlayer))return;
        PLACEMENTS.add(event);
        for(int i=INTERACTIONS.size()-1;i>=0;i--)if(INTERACTIONS.get(i).event().getEntity()==event.getEntity()) {
            INTERACTIONS.get(i).placements().add(event);break;
        }
    }
    @SubscribeEvent public static void finishBlockInteractions(ServerTickEvent.Post event) {
        var interactions=List.copyOf(INTERACTIONS);var placements=List.copyOf(PLACEMENTS);
        INTERACTIONS.clear();PLACEMENTS.clear();
        for(var placement:placements)if(!placement.isCanceled())
            PathAbilityExecution.triggerBlock((ServerPlayer)placement.getEntity(),SrpsTriggers.BLOCK_PLACE,placement.getPos());
        for(var interaction:interactions)if(!interaction.event().isCanceled() && interaction.placements().isEmpty())
            PathAbilityExecution.triggerBlock((ServerPlayer)interaction.event().getEntity(),SrpsTriggers.BLOCK_INTERACT,interaction.event().getPos());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void breakBlock(BlockEvent.BreakEvent event) {
        if(!event.isCanceled() && event.getPlayer() instanceof ServerPlayer player)
            PathAbilityExecution.triggerBlock(player,SrpsTriggers.BLOCK_BREAK,event.getPos());
    }
    @SubscribeEvent public static void damage(LivingDamageEvent.Post event) {
        if(PathAbilityEffects.isSecondary() || event.getNewDamage()<=0)return;
        if(event.getSource().getEntity() instanceof ServerPlayer player && player!=event.getEntity()) {
            int stacks=net.luoshu.srps.neoforge.system.path.hunt.HuntMark.current(event.getEntity()).stacks();
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,event.getEntity(),event.getNewDamage());
            if(stacks>0)PathAbilityExecution.trigger(player,SrpsTriggers.MARKED_HIT,event.getEntity(),stacks);
        }
        if(event.getEntity() instanceof ServerPlayer player)
            PathAbilityExecution.trigger(player,SrpsTriggers.HURT,event.getSource().getEntity(),event.getNewDamage());
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void death(LivingDeathEvent event) {
        if(PathAbilityEffects.isSecondary() || event.isCanceled()
            || !(event.getEntity().level() instanceof ServerLevel level))return;
        for(var player:level.players())if(player!=event.getEntity() && player.distanceToSqr(event.getEntity())<=16*16)
            PathAbilityExecution.trigger(player,SrpsTriggers.ENTITY_DEATH,event.getEntity(),1);
    }

    public static void healthChanged(ServerPlayer player,float before,float after) {
        if(player.connection==null)return;
        PathAbilityExecution.trigger(player,SrpsTriggers.HEALTH_CHANGE,player,(double)after-before);
    }
    public static void move(ServerPlayer player,PathAbilityMovement.Sample movement) {
        PathAbilityExecution.trigger(player,SrpsTriggers.MOVE,null,movement.distance(),movement);
    }
}
