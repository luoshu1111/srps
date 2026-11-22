package net.luoshu.srps.neoforge.client;

import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.client.input.ModInputHandler;
import net.luoshu.srps.neoforge.client.input.AbilityKeyInput;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class PathClientEvents {
    private PathClientEvents() {}
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre event) {
        if (net.luoshu.srps.neoforge.system.path.content.KeyHeldNode.isMouse(event.getButton())) AbilityKeyInput.changed(event.getButton());
    }
    @SubscribeEvent public static void key(InputEvent.Key event) {
        if (event.getAction() != org.lwjgl.glfw.GLFW.GLFW_REPEAT) AbilityKeyInput.changed(event.getKey());
    }
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        ModInputHandler.tick();
        NodeMediaPlayback.tick();
    }
}
