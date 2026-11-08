package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.path.trailblaze.TrailblazeExclusiveTalents;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 只为取得资格的玩家添加水面碰撞，并允许下蹲主动入水。
@Mixin(LiquidBlock.class)
public abstract class TrailblazeWaterMixin {
    @Inject(method="getCollisionShape",at=@At("HEAD"),cancellable=true)
    private void srps$waterSurface(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context,CallbackInfoReturnable<VoxelShape> cir) {
        if(!(context instanceof EntityCollisionContext collision) || !(collision.getEntity() instanceof Player player)
            || !TrailblazeExclusiveTalents.canWalkOnWater(player) || !state.getFluidState().is(FluidTags.WATER)
            || level.getFluidState(pos.above()).is(FluidTags.WATER))return;
        double height=state.getFluidState().getHeight(level,pos);
        if(player.getBoundingBox().minY<pos.getY()+height-0.025)return;
        cir.setReturnValue(Shapes.box(0,0,0,1,height,1));
    }
}
