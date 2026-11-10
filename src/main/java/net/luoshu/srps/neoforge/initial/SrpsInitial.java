package net.luoshu.srps.neoforge.initial;

import net.neoforged.bus.api.IEventBus;

// 统一装配各类对象注册与属性初始化。
public final class SrpsInitial {
    private SrpsInitial() {}
    public static void register(IEventBus bus) {
        SrpsAbilityNodes.REGISTRY.codec();
        SrpsPathData.register(bus);
        bus.addListener(net.luoshu.srps.neoforge.path.general.ability.PathMovementSync::register);
        SrpsSounds.SOUNDS.register(bus);
        SrpsItems.ITEMS.register(bus);
        SrpsEntities.ENTITIES.register(bus);
        SrpsAttributes.ATTRIBUTES.register(bus);
        bus.addListener(SrpsEntities::attributes);
        bus.addListener(SrpsAttributes::modify);
    }
}
