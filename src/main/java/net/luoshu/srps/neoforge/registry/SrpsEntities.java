package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

// 注册带组合碰撞和方块实体显示的幻化实体。
public final class SrpsEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES=DeferredRegister.create(Registries.ENTITY_TYPE,"srps");
    public static final DeferredHolder<EntityType<?>,EntityType<TransfiguredBlockEntity>> TRANSFIGURED_BLOCK=ENTITIES.register("transfigured_block",
        () -> EntityType.Builder.<TransfiguredBlockEntity>of(TransfiguredBlockEntity::new,MobCategory.MISC)
            .sized(.98F,.98F).clientTrackingRange(10).updateInterval(1).build("srps:transfigured_block"));
    private SrpsEntities() {}
}
