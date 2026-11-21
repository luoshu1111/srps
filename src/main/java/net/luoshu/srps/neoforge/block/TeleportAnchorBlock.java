package net.luoshu.srps.neoforge.block;

import com.mojang.serialization.MapCodec;
import net.luoshu.srps.neoforge.block.entity.TeleportAnchorBlockEntity;
import net.luoshu.srps.neoforge.system.path.trailblaze.TeleportAnchors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class TeleportAnchorBlock extends BaseEntityBlock {
    private static final MapCodec<TeleportAnchorBlock> CODEC = simpleCodec(TeleportAnchorBlock::new);

    public TeleportAnchorBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<TeleportAnchorBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new TeleportAnchorBlockEntity(pos, state); }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level,pos,state,placer,stack);
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof TeleportAnchorBlockEntity anchor) {
            TeleportAnchors.placed(server, anchor);
            if (placer instanceof Player player && player.isCreative()) stack.remove(TeleportAnchors.ID);
        }
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level instanceof ServerLevel server
            && level.getBlockEntity(pos) instanceof TeleportAnchorBlockEntity anchor) TeleportAnchors.removed(server, anchor);
        super.onRemove(state, level, pos, next, moved);
    }
}
