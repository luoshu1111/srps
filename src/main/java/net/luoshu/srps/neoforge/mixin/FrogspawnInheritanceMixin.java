package net.luoshu.srps.neoforge.mixin;
import net.luoshu.srps.neoforge.path.propagation.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.FrogspawnBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
// 只给原版孵化的蝌蚪应用卵记录，并在孵化结束移除记录。
@Mixin(FrogspawnBlock.class)
public abstract class FrogspawnInheritanceMixin {
    @Inject(method="hatchFrogspawn",at=@At("HEAD"))
    private void srps$begin(ServerLevel level,BlockPos pos,RandomSource random,CallbackInfo ci) {PropagationExclusiveTalents.beginHatch(level,pos);}
    @Redirect(method="spawnTadpoles",at=@At(value="INVOKE",target="Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean srps$hatch(ServerLevel level,Entity child,ServerLevel original,BlockPos pos,RandomSource random) {return PropagationExclusiveTalents.hatch(level,pos,child);}
    @Inject(method="spawnTadpoles",at=@At("TAIL"))
    private void srps$clear(ServerLevel level,BlockPos pos,RandomSource random,CallbackInfo ci) {PropagationExclusiveTalents.endHatch(level,pos);}
}
