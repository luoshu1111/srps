package net.luoshu.srps.neoforge.initial;

import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.neoforged.bus.api.IEventBus;

// 统一装配各类对象注册与属性初始化。
public final class SrpsInitial {
    private SrpsInitial() {}
    public static void register(IEventBus bus) {
        PathData.register(bus);
        SrpsInheritanceData.register(bus);
        SrpsDevourData.register(bus);
        SrpsTraversalData.register(bus);
        SrpsParticles.PARTICLES.register(bus);
        SrpsSounds.SOUNDS.register(bus);
        SrpsItems.ITEMS.register(bus);
        SrpsEntities.ENTITIES.register(bus);
        SrpsEffects.EFFECTS.register(bus);
        SrpsAttributes.ATTRIBUTES.register(bus);
        bus.addListener(SrpsEntities::attributes);
        bus.addListener(SrpsAttributes::modify);
    }
}
