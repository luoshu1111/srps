package net.luoshu.srps.neoforge;

import java.util.List;
import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("srps_amber_blocks")
@PrefixGameTestTemplate(false)
public final class AmberBlockGameTests {
    @GameTest(template="empty")
    public static void dropsRecipesAndMining(GameTestHelper h) {
        var blocks=List.of(SrpsBlocks.AMBER_CRYSTAL_BLOCK.get(),SrpsBlocks.AMBER_CRYSTAL_FACETED.get(),SrpsBlocks.AMBER_CRYSTAL_BRICKS.get(),SrpsBlocks.AMBER_CRYSTAL_CRACKED.get());
        var pos=h.absolutePos(new BlockPos(1,2,1));
        var all=new java.util.ArrayList<Block>(blocks);all.add(SrpsBlocks.AMBER_CRYSTAL.get());
        for(var block:all) {
            var state=block.defaultBlockState();
            h.assertTrue(state.getDestroySpeed(h.getLevel(),pos)==Blocks.OBSIDIAN.defaultBlockState().getDestroySpeed(h.getLevel(),pos),"amber_obsidian_hardness");
            var drops=Block.getDrops(state,h.getLevel(),pos,null);
            h.assertTrue(drops.size()==1 && drops.getFirst().is(SrpsBlocks.AMBER_CRYSTAL_BLOCK.get().asItem()) && drops.getFirst().getCount()==1,"amber_uniform_drop");
            for(var pickaxe:List.of(Items.WOODEN_PICKAXE,Items.STONE_PICKAXE,Items.IRON_PICKAXE,Items.GOLDEN_PICKAXE,Items.DIAMOND_PICKAXE,Items.NETHERITE_PICKAXE))
                h.assertTrue(new ItemStack(pickaxe).getDestroySpeed(state)>ItemStack.EMPTY.getDestroySpeed(state),"amber_all_pickaxes_faster");
        }
        for(var block:blocks) {
            h.setBlock(new BlockPos(1,2,1),block);
            h.assertTrue(h.getLevel().getBlockEntity(pos)==null,"amber_building_no_lifetime");
            var recipes=h.getLevel().getRecipeManager().getRecipesFor(RecipeType.STONECUTTING,new SingleRecipeInput(new ItemStack(block)),h.getLevel());
            for(var target:blocks)h.assertTrue(recipes.stream().anyMatch(recipe -> {
                var result=recipe.value().getResultItem(h.getLevel().registryAccess());
                return result.is(target.asItem()) && result.getCount()==1;
            }),"amber_stonecutting_all_styles");
        }
        h.succeed();
    }
}
