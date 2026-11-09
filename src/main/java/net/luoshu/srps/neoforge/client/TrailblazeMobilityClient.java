package net.luoshu.srps.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.luoshu.srps.neoforge.network.SrpsMobilityNetwork;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

// 读取攀援持续按键与空中再次跳跃，失焦和菜单打开时发送停止。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class TrailblazeMobilityClient {
    private static boolean sent,jumpWasDown;
    private static int heartbeat;
    private TrailblazeMobilityClient() {}
    @SubscribeEvent public static void tick(ClientTickEvent.Pre event) {
        var mc=Minecraft.getInstance();var p=mc.player;
        if(p==null || mc.getConnection()==null) {sent=false;jumpWasDown=false;heartbeat=0;return;}
        boolean ready=mc.screen==null && mc.isWindowActive();
        var key=mc.options.keySprint.getKey();long window=mc.getWindow().getWindow();
        boolean sprint=key.getType()==InputConstants.Type.MOUSE?GLFW.glfwGetMouseButton(window,key.getValue())==GLFW.GLFW_PRESS:
            key.getType()==InputConstants.Type.KEYSYM && key.getValue()!=GLFW.GLFW_KEY_UNKNOWN && InputConstants.isKeyDown(window,key.getValue());
        boolean climb=ready && sprint && mc.options.keyUp.isDown() && !mc.options.keyShift.isDown()
            && PathDetectorTalents.installedTier(p,PathType.TRAILBLAZE,AffixType.CLIMBING)>=0;
        boolean jump=mc.options.keyJump.isDown();
        boolean dash=ready && jump && !jumpWasDown && !p.onGround()
            && PathDetectorTalents.installedTier(p,PathType.TRAILBLAZE,AffixType.AIR_STEER)>=0;
        jumpWasDown=jump;
        if(climb!=sent || dash || climb && ++heartbeat>=5) {
            PacketDistributor.sendToServer(new SrpsMobilityNetwork.Input(climb,dash));sent=climb;heartbeat=0;
        }
    }
}
