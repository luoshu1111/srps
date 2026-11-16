package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.block.AmberCrystalBlock;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;

public final class SrpsBlocks {
    public static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks("srps");
    public static final DeferredBlock<AmberCrystalBlock> AMBER_CRYSTAL=BLOCKS.registerBlock("amber_crystal",AmberCrystalBlock::new,BlockBehaviour.Properties.of().strength(1.5F,6).noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"srps");
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<AmberCrystalBlockEntity>> AMBER_CRYSTAL_ENTITY=BLOCK_ENTITIES.register("amber_crystal",() -> BlockEntityType.Builder.of(AmberCrystalBlockEntity::new,AMBER_CRYSTAL.get()).build(null));
    private SrpsBlocks() {}
}
