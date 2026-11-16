package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class SrpsEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES=DeferredRegister.create(Registries.ENTITY_TYPE,"srps");
    public static final DeferredHolder<EntityType<?>,EntityType<net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile>> IMAGINARY_ENERGY=ENTITIES.register("imaginary_energy",
        () -> EntityType.Builder.<net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile>of(net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile::new,MobCategory.MISC)
            .sized(.15F,.15F).clientTrackingRange(8).updateInterval(1).noSave().build("srps:imaginary_energy"));
    public static final DeferredHolder<EntityType<?>,EntityType<net.luoshu.srps.neoforge.entity.monster.CondensedZombie>> CONDENSED_ZOMBIE=ENTITIES.register("condensed_zombie",
        () -> EntityType.Builder.of(net.luoshu.srps.neoforge.entity.monster.CondensedZombie::new,MobCategory.CREATURE)
            .sized(.6F,1.95F).clientTrackingRange(8).updateInterval(3).build("srps:condensed_zombie"));
    public static final DeferredHolder<EntityType<?>,EntityType<TransfiguredBlockEntity>> TRANSFIGURED_BLOCK=ENTITIES.register("transfigured_block",
        () -> EntityType.Builder.<TransfiguredBlockEntity>of(TransfiguredBlockEntity::new,MobCategory.MISC)
            .sized(.98F,.98F).clientTrackingRange(10).updateInterval(1).build("srps:transfigured_block"));
    private SrpsEntities() {}
    public static void attributes(net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent event) {
        event.put(CONDENSED_ZOMBIE.get(),net.minecraft.world.entity.monster.Zombie.createAttributes()
            .add(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE).build());
    }
}
