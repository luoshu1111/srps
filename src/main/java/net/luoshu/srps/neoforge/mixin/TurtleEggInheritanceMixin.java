package net.luoshu.srps.neoforge.mixin;
import net.luoshu.srps.neoforge.path.propagation.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
// 幼龟从真实卵孵化时读取遗传，成熟或破坏后清除位置记录。
@Mixin(TurtleEggBlock.class)
public abstract class TurtleEggInheritanceMixin {
    @Inject(method="randomTick",at=@At("HEAD"))
    private void srps$begin(BlockState state,ServerLevel level,BlockPos pos,RandomSource random,CallbackInfo ci) {PropagationExclusiveTalents.beginHatch(level,pos);}
    @Redirect(method="randomTick",at=@At(value="INVOKE",target="Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean srps$hatch(ServerLevel level,Entity child,BlockState state,ServerLevel original,BlockPos pos,RandomSource random) {return PropagationExclusiveTalents.hatch(level,pos,child);}
    @Inject(method="randomTick",at=@At("TAIL"))
    private void srps$clear(BlockState state,ServerLevel level,BlockPos pos,RandomSource random,CallbackInfo ci) {PropagationExclusiveTalents.endHatch(level,pos);}
}
