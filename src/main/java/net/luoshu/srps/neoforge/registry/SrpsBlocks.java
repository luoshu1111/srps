package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.block.TruckFigurineBlock;
import net.luoshu.srps.neoforge.item.TeleportAnchorItem;
import net.luoshu.srps.neoforge.block.SettledAmberBlock;
import net.luoshu.srps.neoforge.block.AmberCrystalBlock;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.luoshu.srps.neoforge.block.TeleportAnchorBlock;
import net.luoshu.srps.neoforge.block.entity.TeleportAnchorBlockEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;
import net.minecraft.world.level.material.PushReaction;

public final class SrpsBlocks {
    public static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks("srps");
    public static final DeferredBlock<AmberCrystalBlock> AMBER_CRYSTAL=BLOCKS.registerBlock("amber_crystal",AmberCrystalBlock::new,BlockBehaviour.Properties.of().strength(50,6).pushReaction(PushReaction.BLOCK));
    public static final DeferredBlock<SettledAmberBlock> SETTLED_AMBER=BLOCKS.registerBlock(
        "settled_amber",SettledAmberBlock::new,
        BlockBehaviour.Properties.of().strength(-1,3600000).noLootTable().pushReaction(PushReaction.BLOCK)
            .isValidSpawn((state,level,pos,type) -> false).isRedstoneConductor((state,level,pos) -> false)
            .isSuffocating((state,level,pos) -> false).isViewBlocking((state,level,pos) -> false));
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"srps");
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<AmberCrystalBlockEntity>> AMBER_CRYSTAL_ENTITY=BLOCK_ENTITIES.register("amber_crystal",() -> BlockEntityType.Builder.of(AmberCrystalBlockEntity::new,AMBER_CRYSTAL.get()).build(null));
    public static final DeferredBlock<Block> AMBER_CRYSTAL_BLOCK=BLOCKS.registerSimpleBlock("amber_crystal_block",BlockBehaviour.Properties.of().strength(50,6));
    public static final DeferredBlock<Block> AMBER_CRYSTAL_FACETED=BLOCKS.registerSimpleBlock("amber_crystal_faceted",BlockBehaviour.Properties.of().strength(50,6));
    public static final DeferredBlock<Block> AMBER_CRYSTAL_BRICKS=BLOCKS.registerSimpleBlock("amber_crystal_bricks",BlockBehaviour.Properties.of().strength(50,6));
    public static final DeferredBlock<Block> AMBER_CRYSTAL_CRACKED=BLOCKS.registerSimpleBlock("amber_crystal_cracked",BlockBehaviour.Properties.of().strength(50,6));
    public static final DeferredRegister.Items ITEMS=DeferredRegister.createItems("srps");
    public static final DeferredBlock<TruckFigurineBlock> TRUCK_FIGURINE = BLOCKS.registerBlock("truck_figurine",
        TruckFigurineBlock::new, BlockBehaviour.Properties.of().strength(1).noOcclusion());
    public static final DeferredBlock<TeleportAnchorBlock> TELEPORT_ANCHOR=BLOCKS.registerBlock("teleport_anchor",
        TeleportAnchorBlock::new, BlockBehaviour.Properties.of().strength(2).noOcclusion().noCollission().pushReaction(PushReaction.BLOCK));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<TeleportAnchorBlockEntity>> TELEPORT_ANCHOR_ENTITY=
        BLOCK_ENTITIES.register("teleport_anchor",() -> BlockEntityType.Builder.of(TeleportAnchorBlockEntity::new,TELEPORT_ANCHOR.get()).build(null));
    static {
        ITEMS.registerItem("teleport_anchor", p -> new TeleportAnchorItem(TELEPORT_ANCHOR.get(), p), new Item.Properties().stacksTo(1).fireResistant());
        ITEMS.registerSimpleBlockItem(TRUCK_FIGURINE);
        ITEMS.registerSimpleBlockItem(AMBER_CRYSTAL_BLOCK);
        ITEMS.registerSimpleBlockItem(AMBER_CRYSTAL_FACETED);
        ITEMS.registerSimpleBlockItem(AMBER_CRYSTAL_BRICKS);
        ITEMS.registerSimpleBlockItem(AMBER_CRYSTAL_CRACKED);
    }
    private SrpsBlocks() {}
}
