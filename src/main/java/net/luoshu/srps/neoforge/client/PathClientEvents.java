package net.luoshu.srps.neoforge.client;

import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.client.input.ModInputHandler;
import net.luoshu.srps.neoforge.client.input.AbilityKeyInput;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.bus.api.EventPriority;
import net.minecraft.client.Minecraft;
import net.luoshu.srps.neoforge.system.path.elation.EntityResize;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class PathClientEvents {
    private PathClientEvents() {}
    @SubscribeEvent public static void resizeCamera(CalculateDetachedCameraDistanceEvent event) {
        if (event.getCamera().getEntity() instanceof Player player) {
            var modifier = player.getAttribute(Attributes.SCALE).getModifier(EntityResize.ID);
            if (modifier != null) event.setDistance((float)(event.getDistance() / (1 + modifier.amount())));
        }
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void resizeFov(ComputeFovModifierEvent event) {
        var options = Minecraft.getInstance().options;
        if (options.getCameraType().isFirstPerson()) return;
        var player = event.getPlayer();
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        var modifier = speed.getModifier(EntityResize.ID);
        double walk = player.getAbilities().getWalkingSpeed();
        if (modifier == null || walk <= 0) return;
        double current = speed.getValue();
        double unscaled = current / (1 + modifier.amount());
        double correction = event.getFovModifier() * (unscaled - current) / (walk + current);
        event.setNewFovModifier((float)(event.getNewFovModifier() + options.fovEffectScale().get() * correction));
    }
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
