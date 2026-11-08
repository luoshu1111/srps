package net.luoshu.srps.neoforge.initial;

import java.util.function.Supplier;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.path.propagation.bug.YzcEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;

// 注册繁育虫实体及基础属性。
public final class SrpsEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, SrpsNeoForge.MOD_ID);
    public static final Supplier<EntityType<YzcEntity>> YZC = ENTITIES.register("yzc", () ->
        EntityType.Builder.of(YzcEntity::new, MobCategory.CREATURE).sized(1.4F, 1.2F).clientTrackingRange(10).build("srps:yzc"));
    private SrpsEntities() {}
    public static void attributes(EntityAttributeCreationEvent event) { event.put(YZC.get(), YzcEntity.attributes().build()); }
}
