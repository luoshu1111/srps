package net.luoshu.srps.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.render.entity.TransfiguredBlockRenderer;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.lwjgl.glfw.GLFW;

// 注册客户端命途界面快捷键和虚数能HUD。
@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class PathClient {
    public static final KeyMapping OPEN = new KeyMapping("key.srps.paths", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.srps");
    private PathClient() {}
    @SubscribeEvent
    public static void reloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener)manager ->
            net.luoshu.srps.neoforge.render.entity.GradedSkinTextures.clear());
    }
    @SubscribeEvent
    public static void models(ModelEvent.RegisterAdditional event) {
        event.register(net.luoshu.srps.neoforge.render.entity.ErosionCrackLayer.BRANCH_MODEL);
    }
    @SubscribeEvent
    public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        if(net.neoforged.fml.ModList.get().isLoaded("cloth_config"))
            net.neoforged.fml.ModList.get().getModContainerById(SrpsNeoForge.MOD_ID).orElseThrow()
                .registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
                    (container,parent) -> net.luoshu.srps.neoforge.client.ui.PathConfigScreen.create(parent));
    }
    @SubscribeEvent
    public static void renderBuffers(RegisterRenderBuffersEvent event) {
        TransfiguredBlockRenderer.registerBuffers(event);
        net.luoshu.srps.neoforge.render.entity.ErosionCrackLayer.registerBuffers(event);
    }
    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) throws java.io.IOException {
        net.luoshu.srps.neoforge.render.entity.ErosionCrackLayer.shaders(event);
    }
    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(net.luoshu.srps.neoforge.registry.SrpsEntities.CONDENSED_ZOMBIE.get(),net.luoshu.srps.neoforge.render.entity.CondensedZombieRenderer::new);
        event.registerEntityRenderer(net.luoshu.srps.neoforge.registry.SrpsEntities.TRANSFIGURED_BLOCK.get(),TransfiguredBlockRenderer::new);
    }
    @SubscribeEvent
    public static void layers(EntityRenderersEvent.AddLayers event) {
        for(var type:event.getEntityTypes())net.luoshu.srps.neoforge.render.entity.ErosionCrackLayer.attach(event.getRenderer(type));
        for(var skin:event.getSkins())net.luoshu.srps.neoforge.render.entity.ErosionCrackLayer.attach(event.getSkin(skin));
    }
    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) { event.register(OPEN); }
    @SubscribeEvent
    public static void hud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath("srps", "imaginary_energy"),
            net.luoshu.srps.neoforge.client.hud.ImaginaryEnergyHud::render);
    }
}
