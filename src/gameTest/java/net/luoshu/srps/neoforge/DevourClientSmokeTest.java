package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.initial.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.client.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// 通过真实客户端使用键验证空手持续吞食、动画进度和松手中断。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class DevourClientSmokeTest {
    private static int stage,ticks,total;
    private static volatile boolean ready;
    private DevourClientSmokeTest() {}
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
    private static void server(java.util.function.Consumer<ServerPlayer> action) {
        var mc=Minecraft.getInstance();mc.getSingleplayerServer().execute(() -> action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())));
    }
    private static void shot(String name) {var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"devour-"+name+".png",mc.getMainRenderTarget(),message -> {});}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.devourSmoke"))return;
        var mc=Minecraft.getInstance();if(mc.player==null || mc.getSingleplayerServer()==null)return;
        if(++total>2400)throw new IllegalStateException("Devour client smoke timeout at "+stage);
        ticks++;
        switch(stage) {
            case 0 -> {
                if(ticks<100)return;mc.player.closeContainer();mc.options.hideGui=false;mc.options.setCameraType(CameraType.FIRST_PERSON);
                server(p -> {
                    PathRewards.unlock(p,PathType.VORACITY);PathData.setLevel(p,PathType.VORACITY,40);PathData.setPathExp(p,PathType.VORACITY,10000);MainPathManager.select(p,PathType.VORACITY);
                    p.getAttribute(SrpsAttributes.ENERGY_RECOVERY).setBaseValue(0);PathData.setMaxImaginaryEnergy(p,100);PathData.setImaginaryEnergy(p,100);
                    if(PathDetectorTalents.unlockedTier(p,PathType.VORACITY,AffixType.DEVOUR_ITEM)<0)PathDetectorTalents.purchase(p,PathType.VORACITY,AffixType.DEVOUR_ITEM,0);
                    PathDetectorTalents.install(p,PathType.VORACITY,0,AffixType.DEVOUR_ITEM,0);
                    p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.IRON_SWORD));ready=true;
                });stage=1;ticks=0;
            }
            case 1 -> {
                if(!ready || ticks<40 || mc.player.getOffhandItem().isEmpty())return;
                mc.options.keyUse.setDown(true);stage=2;ticks=0;
            }
            case 2 -> {
                if(ticks==45) {require(mc.player.getData(SrpsDevourData.ACTIVITY)>0,"Held real use key did not start server meal");shot("empty-hand-eating-progress");}
                if(ticks<125)return;
                require(mc.player.getOffhandItem().isEmpty(),"Real sustained right click did not consume weapon");
                require(mc.player.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST),"Completed devour did not sync reward");
                mc.options.keyUse.setDown(false);shot("completed");server(p -> p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.IRON_SWORD)));stage=3;ticks=0;
            }
            case 3 -> {if(ticks<20)return;mc.options.keyUse.setDown(true);stage=4;ticks=0;}
            case 4 -> {if(ticks<45)return;require(mc.player.getData(SrpsDevourData.ACTIVITY)>0,"Second meal did not start");mc.options.keyUse.setDown(false);stage=5;ticks=0;}
            case 5 -> {
                if(ticks<100)return;require(!mc.player.getOffhandItem().isEmpty() && mc.player.getData(SrpsDevourData.ACTIVITY)==0,"Release did not stop meal without consuming");
                shot("released-cancelled");System.out.println("Devour client smoke completed: real key hold, authoritative progress, eating animation, reward sync and release cancellation.");mc.stop();
            }
        }
    }
}
