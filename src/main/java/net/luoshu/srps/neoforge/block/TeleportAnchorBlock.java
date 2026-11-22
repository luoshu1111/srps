package net.luoshu.srps.neoforge.block;

import com.mojang.serialization.MapCodec;
import java.util.function.BiConsumer;
import net.luoshu.srps.neoforge.block.entity.TeleportAnchorBlockEntity;
import net.luoshu.srps.neoforge.system.path.trailblaze.TeleportAnchors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class TeleportAnchorBlock extends BaseEntityBlock {
    private static final MapCodec<TeleportAnchorBlock> CODEC = simpleCodec(TeleportAnchorBlock::new);

    private static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    public TeleportAnchorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HALF,DoubleBlockHalf.LOWER));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HALF);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var above = context.getClickedPos().above();
        var level = context.getLevel();
        return !level.isOutsideBuildHeight(above) && level.getBlockState(above).canBeReplaced(context) ? defaultBlockState() : null;
    }

    private boolean lower(BlockState state) {
        return state.is(this) && state.getValue(HALF) == DoubleBlockHalf.LOWER;
    }

    @Override protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                               BlockPos pos, BlockPos neighborPos) {
        if (!lower(state) && direction == Direction.DOWN && !lower(neighbor)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state,direction,neighbor,level,pos,neighborPos);
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (lower(state) && !level.isOutsideBuildHeight(pos.above()) && level.isEmptyBlock(pos.above()))
            level.setBlockAndUpdate(pos.above(),state.setValue(HALF,DoubleBlockHalf.UPPER));
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && !lower(state) && lower(level.getBlockState(pos.below())))
            level.destroyBlock(pos.below(),false);
        return super.playerWillDestroy(level,pos,state,player);
    }

    @Override protected MapCodec<TeleportAnchorBlock> codec() { return CODEC; }

    @Override protected void onExplosionHit(BlockState state, Level level, BlockPos pos, Explosion explosion,
                                            BiConsumer<ItemStack, BlockPos> dropConsumer) {}

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return lower(state) ? new TeleportAnchorBlockEntity(pos, state) : null; }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level,pos,state,placer,stack);
        level.setBlockAndUpdate(pos.above(),state.setValue(HALF,DoubleBlockHalf.UPPER));
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof TeleportAnchorBlockEntity anchor) {
            TeleportAnchors.placed(server, anchor);
            if (placer instanceof Player player && player.isCreative()) stack.remove(TeleportAnchors.ID);
        }
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level instanceof ServerLevel server) {
            if (!lower(state) && lower(level.getBlockState(pos.below()))) level.destroyBlock(pos.below(),true);
            if (level.getBlockEntity(pos) instanceof TeleportAnchorBlockEntity anchor) TeleportAnchors.removed(server,anchor);
        }
        super.onRemove(state, level, pos, next, moved);
    }
}
