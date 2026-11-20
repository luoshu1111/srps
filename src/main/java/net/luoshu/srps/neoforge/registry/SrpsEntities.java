package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.entity.misc.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.*;
import net.neoforged.neoforge.registries.*;
import net.luoshu.srps.neoforge.entity.monster.CondensedZombie;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;

public final class SrpsEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES=DeferredRegister.create(Registries.ENTITY_TYPE,"srps");
    public static final DeferredHolder<EntityType<?>,EntityType<ImaginaryEnergyProjectile>> IMAGINARY_ENERGY=ENTITIES.register("imaginary_energy",
        () -> EntityType.Builder.<ImaginaryEnergyProjectile>of(ImaginaryEnergyProjectile::new,MobCategory.MISC)
            .sized(.15F,.15F).clientTrackingRange(8).updateInterval(1).noSave().build("srps:imaginary_energy"));
    public static final DeferredHolder<EntityType<?>,EntityType<CondensedZombie>> CONDENSED_ZOMBIE=ENTITIES.register("condensed_zombie",
        () -> EntityType.Builder.of(CondensedZombie::new,MobCategory.CREATURE)
            .sized(.6F,1.95F).clientTrackingRange(8).updateInterval(3).build("srps:condensed_zombie"));
    public static final DeferredHolder<EntityType<?>,EntityType<TransfiguredBlockEntity>> TRANSFIGURED_BLOCK=ENTITIES.register("transfigured_block",
        () -> EntityType.Builder.<TransfiguredBlockEntity>of(TransfiguredBlockEntity::new,MobCategory.MISC)
            .sized(.98F,.98F).clientTrackingRange(10).updateInterval(1).build("srps:transfigured_block"));
    public static final DeferredHolder<EntityType<?>,EntityType<AmberCrystalEntity>> AMBER_FORMATION=ENTITIES.register("amber_formation",
        () -> EntityType.Builder.<AmberCrystalEntity>of(AmberCrystalEntity::new,MobCategory.MISC)
            .sized(1,1).clientTrackingRange(10).updateInterval(1).build("srps:amber_formation"));
    private SrpsEntities() {}
    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(CONDENSED_ZOMBIE.get(),Zombie.createAttributes()
            .add(Attributes.ENTITY_INTERACTION_RANGE).build());
    }
}
