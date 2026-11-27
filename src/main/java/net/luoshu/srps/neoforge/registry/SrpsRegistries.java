package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.system.path.trailblaze.TeleportAnchors;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraft.world.item.CreativeModeTabs;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.item.*;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.neoforged.bus.api.IEventBus;

public final class SrpsRegistries {
    private static void registerCreativeTab(IEventBus bus) {
        var tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "srps");
        tabs.register("main", () -> CreativeModeTab.builder()
            .title(Texts.component("itemGroup.srps.main"))
            .icon(() -> SrpsBlocks.TELEPORT_ANCHOR.asItem().getDefaultInstance())
            .displayItems((parameters, output) -> {
                BuiltInRegistries.ITEM.holders()
                    .filter(item -> item.key().location().getNamespace().equals("srps"))
                    .forEach(item -> output.accept(item.value()));
                parameters.holders().lookup(PathReferencePreset.REGISTRY).ifPresent(presets ->
                    presets.listElements().forEach(preset -> output.accept(PathReferencePage.creativeStack(preset))));
            }).build());
        tabs.register(bus);
    }
    private SrpsRegistries() {}
    public static void bootstrapContent() {
        SrpsPaths.bootstrap();SrpsTriggers.bootstrap();SrpsAbilityNodes.bootstrap();
    }
    public static void register(IEventBus bus) {
        bootstrapContent();
        PathType.REGISTRY.freeze();
        PathAbilityRule.Trigger.REGISTRY.freeze();
        PathAbilityDesign.Kind.freeze();
        bus.addListener(SrpsUiThemes::register);
        bus.addListener((DataPackRegistryEvent.NewRegistry event) ->
            event.dataPackRegistry(PathReferencePreset.REGISTRY,PathReferencePreset.CODEC,PathReferencePreset.CODEC));
        PathReferencePage.ITEMS.register(bus);
        PathAccessory.ITEMS.register(bus);
        PathAccessory.COMPONENTS.register(bus);
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) -> event.enqueueWork(() ->
            top.theillusivec4.curios.api.CuriosApi.registerCurioPredicate(
                net.minecraft.resources.ResourceLocation.parse("srps:path_accessory"), result -> result.stack().getItem() instanceof PathAccessory)));
        registerCreativeTab(bus);
        PathReferencePage.COMPONENTS.register(bus);
        TeleportAnchors.COMPONENTS.register(bus);
        bus.addListener(TeleportAnchors::registerTickets);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS) event.accept(SrpsBlocks.TELEPORT_ANCHOR);
        });
        ReferenceChestLoot.TYPES.register(bus);
        SrpsPathData.register(bus);
        SrpsSounds.SOUNDS.register(bus);
        SrpsMobEffects.EFFECTS.register(bus);
        SrpsBlocks.BLOCKS.register(bus);
        SrpsBlocks.ITEMS.register(bus);
        SrpsBlocks.BLOCK_ENTITIES.register(bus);
        SrpsEntities.ENTITIES.register(bus);
        bus.addListener(SrpsEntities::attributes);
        SrpsAttributes.ATTRIBUTES.register(bus);
        bus.addListener(SrpsAttributes::modify);
    }
}
