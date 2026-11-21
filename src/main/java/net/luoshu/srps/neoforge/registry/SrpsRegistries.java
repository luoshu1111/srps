package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.system.path.trailblaze.TeleportAnchors;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraft.world.item.CreativeModeTabs;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.item.*;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.neoforged.bus.api.IEventBus;

public final class SrpsRegistries {
    private SrpsRegistries() {}
    public static void bootstrapContent() {
        SrpsPaths.bootstrap();SrpsTriggers.bootstrap();SrpsAbilityNodes.bootstrap();
    }
    public static void register(IEventBus bus) {
        bootstrapContent();
        PathType.REGISTRY.freeze();
        PathAbilityRule.Trigger.REGISTRY.freeze();
        PathAbilityDesign.Kind.REGISTRY.freeze();
        SrpsAbilityNodes.REGISTRY.freeze();
        bus.addListener(SrpsUiThemes::register);
        bus.addListener((DataPackRegistryEvent.NewRegistry event) ->
            event.dataPackRegistry(PathReferencePreset.REGISTRY,PathReferencePreset.CODEC,PathReferencePreset.CODEC));
        PathReferencePage.ITEMS.register(bus);
        PathReferencePage.COMPONENTS.register(bus);
        TeleportAnchors.COMPONENTS.register(bus);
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
