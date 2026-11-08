package net.luoshu.srps.neoforge.client;

import com.mojang.math.Axis;
import net.luoshu.srps.neoforge.network.SrpsDevourNetwork;
import net.luoshu.srps.neoforge.initial.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.luoshu.srps.neoforge.path.voracity.VoracityExclusiveTalents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;

// 持续发送吞食按键心跳，按服务端进度显示空手进食动作。
// @EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class DevourClient {
    private static boolean sent;
    private static int heartbeat;
    private DevourClient() {}
    private static boolean eligible() {
        var mc=Minecraft.getInstance();var p=mc.player;
        return p!=null && VoracityExclusiveTalents.available(p) && (PathDetectorTalents.installedTier(p,PathType.VORACITY,AffixType.DEVOUR_ENTITY)>=0
            || PathDetectorTalents.installedTier(p,PathType.VORACITY,AffixType.DEVOUR_BLOCK)>=0 || PathDetectorTalents.installedTier(p,PathType.VORACITY,AffixType.DEVOUR_ITEM)>=0);
    }
    @SubscribeEvent public static void input(InputEvent.InteractionKeyMappingTriggered event) {
        if(event.isUseItem() && eligible()) {event.setCanceled(true);event.setSwingHand(false);}
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || mc.getConnection()==null) {sent=false;heartbeat=0;return;}
        boolean held=mc.screen==null && mc.isWindowActive() && mc.options.keyUse.isDown() && eligible();
        if(held && (!sent || heartbeat++>=4)) {PacketDistributor.sendToServer(new SrpsDevourNetwork.Hold(true));sent=true;heartbeat=0;}
        else if(!held && sent) {PacketDistributor.sendToServer(new SrpsDevourNetwork.Hold(false));sent=false;heartbeat=0;}
    }
    @SubscribeEvent public static void hand(RenderHandEvent event) {
        var mc=Minecraft.getInstance();var p=mc.player;
        if(p==null || event.getHand()!=InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty() || p.getData(SrpsDevourData.ACTIVITY)==0)return;
        if(!(mc.getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer renderer))return;
        var pose=event.getPoseStack();pose.pushPose();
        float phase=(p.tickCount+event.getPartialTick())*.8f;float bob=(float)Math.abs(Math.sin(phase))*.08f;
        int side=p.getMainArm()==HumanoidArm.RIGHT?1:-1;
        pose.translate(side*(.42-bob),-.45+bob,-.65);
        pose.mulPose(Axis.XP.rotationDegrees(-20));pose.mulPose(Axis.ZP.rotationDegrees(side*(25+(float)Math.sin(phase)*5)));
        if(side==1)renderer.renderRightHand(pose,event.getMultiBufferSource(),event.getPackedLight(),p);
        else renderer.renderLeftHand(pose,event.getMultiBufferSource(),event.getPackedLight(),p);
        pose.popPose();event.setCanceled(true);
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post event) {
        var mc=Minecraft.getInstance();var p=mc.player;if(p==null || mc.options.hideGui)return;
        int activity=p.getData(SrpsDevourData.ACTIVITY);if(activity<=0)return;
        int ordinal=activity/1001-1,progress=activity%1001;
        if(ordinal<0 || ordinal>=AffixType.values().length)return;
        var g=event.getGuiGraphics();int x=g.guiWidth()/2-50,y=g.guiHeight()/2+25;
        g.fill(x,y,x+100,y+5,0xAA18222A);g.fill(x,y,x+progress/10,y+5,0xFFB6D5B1);
        g.drawCenteredString(mc.font,AffixType.values()[ordinal].displayName()+" "+progress/10+"%",x+50,y+9,0xFFE2EBE0);
    }
}
