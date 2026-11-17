package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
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
