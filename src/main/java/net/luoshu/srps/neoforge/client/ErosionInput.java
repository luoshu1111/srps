package net.luoshu.srps.neoforge.client;

import net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.luoshu.srps.neoforge.network.ErosionPossessionSync;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class ErosionInput {
    private static Player owner;
    private static ErosionPossessionSync target;
    private static int steps;
    private ErosionInput() {}
    @SubscribeEvent public static void keys(ClientTickEvent.Pre event) {
        var minecraft=Minecraft.getInstance();
        if(minecraft.player==null || !AbundanceErosion.terminal(minecraft.player))return;
        for(var key:minecraft.options.keyHotbarSlots)while(key.consumeClick()) {}
        while(minecraft.options.keyDrop.consumeClick()) {}
        while(minecraft.options.keySwapOffhand.consumeClick()) {}
    }
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent event) {
        var player=Minecraft.getInstance().player;
        if(player!=null && AbundanceErosion.terminal(player))event.setCanceled(true);
    }
    public static void receive(Player player,ErosionPossessionSync pose) {
        owner=player;target=pose;steps=3;
        player.setYRot(pose.yaw());player.setXRot(pose.pitch());player.setYHeadRot(pose.yaw());player.setYBodyRot(pose.yaw());
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var player=Minecraft.getInstance().player;
        if(player==null || player!=owner || !AbundanceErosion.terminal(player)) {owner=null;target=null;steps=0;return;}
        if(Minecraft.getInstance().isPaused())return;
        player.bob=0;player.oBob=0;
        if(target==null || steps==0)return;
        var current=new ErosionPossessionSync(player.getX(),player.getY(),player.getZ(),player.getYRot(),player.getXRot());
        boolean teleport=player.position().distanceToSqr(new Vec3(target.x(),target.y(),target.z()))>256;
        var next=current.interpolate(target,teleport?1:1.0/steps);steps--;
        player.setPos(next.x(),next.y(),next.z());player.setYRot(next.yaw());player.setXRot(next.pitch());
        player.setYHeadRot(next.yaw());player.setYBodyRot(next.yaw());player.setDeltaMovement(Vec3.ZERO);
        if(teleport) {player.xo=next.x();player.yo=next.y();player.zo=next.z();player.yRotO=next.yaw();player.xRotO=next.pitch();steps=0;}
        player.calculateEntityAnimation(false);
    }
    @SubscribeEvent public static void move(MovementInputUpdateEvent event) {
        if(!AbundanceErosion.terminal(event.getEntity()))return;
        var input=event.getInput();
        input.forwardImpulse=0;input.leftImpulse=0;
        input.up=false;input.down=false;input.left=false;input.right=false;input.jumping=false;input.shiftKeyDown=false;
    }
    @SubscribeEvent public static void interact(InputEvent.InteractionKeyMappingTriggered event) {
        var player=Minecraft.getInstance().player;
        if(player!=null && AbundanceErosion.terminal(player)) {event.setCanceled(true);event.setSwingHand(false);}
    }
}
