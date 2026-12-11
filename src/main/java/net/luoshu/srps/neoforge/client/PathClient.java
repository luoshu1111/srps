package net.luoshu.srps.neoforge.client;

import net.luoshu.srps.neoforge.client.ui.ReferencePageTooltip;
import net.luoshu.srps.neoforge.client.ui.PathUiResources;
import net.luoshu.srps.neoforge.client.ui.PathUiSkin;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.item.PathAccessory;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.luoshu.srps.neoforge.block.entity.TeleportAnchorBlockEntity;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.client.input.ModKeyMappings;
import net.luoshu.srps.neoforge.render.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import java.io.IOException;
import net.luoshu.srps.neoforge.client.hud.ImaginaryEnergyHud;
import net.luoshu.srps.neoforge.client.ui.PathConfigScreen;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.registry.SrpsEntities;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class PathClient {
    private PathClient() {}
    @SubscribeEvent
    public static void themeResourcePacks(AddPackFindersEvent event) {
        event.addPackFinders(ResourceLocation.parse("srps:resourcepacks/rose_orbit"), PackType.CLIENT_RESOURCES,
            Texts.component("srps.ui_pack.rose_orbit"), PackSource.BUILT_IN, true, Pack.Position.BOTTOM);
        event.addPackFinders(ResourceLocation.parse("srps:resourcepacks/violet_corona"), PackType.CLIENT_RESOURCES,
            Texts.component("srps.ui_pack.violet_corona"), PackSource.BUILT_IN, false, Pack.Position.BOTTOM);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void reloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(PathUiResources.THEMES);
        event.registerReloadListener((ResourceManagerReloadListener)manager -> {
            PathUiSkin.reloadPalettes();
            GradedSkinTextures.clear();
            PathVisuals.preloadLogos();
            ReferencePageTooltip.prepareRenderer();
        });
    }
    @SubscribeEvent
    public static void models(ModelEvent.RegisterAdditional event) {
        event.register(ErosionCrackLayer.BRANCH_MODEL);
    }
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        CuriosRendererRegistry.register(PathAccessory.GUNMU.get(), GunmuRenderer::new);
        if(ModList.get().isLoaded("cloth_config"))
            ModList.get().getModContainerById(SrpsNeoForge.MOD_ID).orElseThrow()
                .registerExtensionPoint(IConfigScreenFactory.class,
                    (container,parent) -> PathConfigScreen.create(parent));
    }
    @SubscribeEvent
    public static void renderBuffers(RegisterRenderBuffersEvent event) {
        TransfiguredBlockRenderer.registerBuffers(event);
        ErosionCrackLayer.registerBuffers(event);
        event.registerRenderBuffer(VoidrangerLayer.OVERLAY);
    }
    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) throws IOException {
        ErosionCrackLayer.shaders(event);
        TransfiguredBlockRenderer.shaders(event);
    }
    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(SrpsBlocks.TELEPORT_ANCHOR_ENTITY.get(), ctx -> {
            var renderer = new GeoBlockRenderer<TeleportAnchorBlockEntity>(
                new DefaultedBlockGeoModel<>(ResourceLocation.parse("srps:teleport_anchor"))) {
                @Override public AABB getRenderBoundingBox(TeleportAnchorBlockEntity anchor) {
                    return new AABB(anchor.getBlockPos()).expandTowards(0,1,0);
                }
            }.withScale(0.57f);
            return renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
        });
        event.registerEntityRenderer(SrpsEntities.IMAGINARY_ENERGY.get(),NoopRenderer::new);
        event.registerEntityRenderer(SrpsEntities.HUNT_ARROW.get(),HuntArrowRenderer::new);
        event.registerEntityRenderer(SrpsEntities.CONDENSED_ZOMBIE.get(),CondensedZombieRenderer::new);
        event.registerEntityRenderer(SrpsEntities.TRANSFIGURED_BLOCK.get(),TransfiguredBlockRenderer::new);
    }
    @SubscribeEvent
    public static void layers(EntityRenderersEvent.AddLayers event) {
        for(var type:event.getEntityTypes()) {
            ErosionCrackLayer.attach(event.getRenderer(type));
            VoidrangerLayer.attach(event.getRenderer(type));
        }
        for(var skin:event.getSkins())ErosionCrackLayer.attach(event.getSkin(skin));
    }
    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        ModKeyMappings.register(event);
    }
    @SubscribeEvent
    public static void hud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath("srps", "imaginary_energy"),
            ImaginaryEnergyHud::render);
    }
}
