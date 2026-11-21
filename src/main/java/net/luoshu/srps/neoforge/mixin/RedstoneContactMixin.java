package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class RedstoneContactMixin {
    @Shadow protected abstract BlockState asState();

    @Inject(method = "entityInside", at = @At("RETURN"))
    private void srps$unlockFromContact(Level level, BlockPos pos, Entity entity, CallbackInfo callback) {
        if (!(entity instanceof ServerPlayer player) || player.isSpectator() || player.isIgnoringBlockTriggers()) return;
        var before = asState();
        var block = before.getBlock();
        if (!(block instanceof BasePressurePlateBlock) && !(block instanceof TripWireBlock)) return;
        var after = level.getBlockState(pos);
        if (after.is(block) && !after.equals(before)) PathRewards.unlock(player, SrpsPaths.ERUDITION);
    }
}
