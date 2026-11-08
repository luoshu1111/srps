package net.luoshu.srps.neoforge.mixin;
import net.luoshu.srps.neoforge.path.propagation.EggInheritanceStore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
// 破坏或替换卵时立即清理，阻止同位置新卵继承旧记录。
@Mixin(BlockBehaviour.class)
public abstract class EggRemovalMixin {
    @Inject(method="onRemove",at=@At("HEAD"))
    private void srps$clearEgg(BlockState old,Level level,BlockPos pos,BlockState replacement,boolean moving,CallbackInfo ci) {
        if(level instanceof ServerLevel server && (old.is(Blocks.TURTLE_EGG) || old.is(Blocks.FROGSPAWN)) && !old.is(replacement.getBlock()))
            EggInheritanceStore.get(server).remove(pos);
    }
}
