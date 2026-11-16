package net.luoshu.srps.neoforge.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;

public final class AmberCrystalBlock extends BaseEntityBlock {
    public static final MapCodec<AmberCrystalBlock> CODEC=simpleCodec(AmberCrystalBlock::new);
    public AmberCrystalBlock(Properties properties) {super(properties);}
    @Override protected MapCodec<? extends BaseEntityBlock> codec() {return CODEC;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {return new AmberCrystalBlockEntity(pos,state);}
    @Override protected RenderShape getRenderShape(BlockState state) {return RenderShape.MODEL;}
}
