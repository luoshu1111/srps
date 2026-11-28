package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.system.path.preservation.AmberCoating;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class AmberChunkMixin {
    @Inject(method="setBlockState", at=@At("RETURN"))
    private void srps$amberBlockChanged(BlockPos pos, BlockState next, boolean moving, CallbackInfoReturnable<BlockState> result) {
        var previous = result.getReturnValue();
        if (previous != null) AmberCoating.blockChanged(((LevelChunk)(Object)this).getLevel(), pos, !next.is(previous.getBlock()));
    }
}
