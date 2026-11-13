package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 集中注册独立攻击、防御与虚数能恢复属性。
public final class SrpsAttributes {
    public static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(Registries.ATTRIBUTE, SrpsNeoForge.MOD_ID);
    public static final DeferredHolder<Attribute, Attribute> ATTACK = ATTRIBUTES.register("path_attack",
        () -> new RangedAttribute("attribute.srps.path_attack", 1, 1, 5000).setSyncable(true));
    public static final DeferredHolder<Attribute, Attribute> DEFENSE = ATTRIBUTES.register("path_defense",
        () -> new RangedAttribute("attribute.srps.path_defense", 0, 0, 9000).setSyncable(true));
    public static final DeferredHolder<Attribute, Attribute> ENERGY_RECOVERY = ATTRIBUTES.register("imaginary_energy_recovery",
        () -> new RangedAttribute("attribute.srps.imaginary_energy_recovery", 1, 0, 1000000).setSyncable(true));
    private SrpsAttributes() {}
    public static void modify(EntityAttributeModificationEvent event) {
        for (var type : event.getTypes()) {
            event.add(type, ATTACK);
            event.add(type, DEFENSE);
        }
        event.add(net.minecraft.world.entity.EntityType.PLAYER, ENERGY_RECOVERY);
        event.add(net.minecraft.world.entity.EntityType.ZOMBIE,net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE);
    }
}
