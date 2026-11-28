package net.luoshu.srps.neoforge.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCoating;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class AmberBlockStateMixin {
    @ModifyReturnValue(method="getDestroySpeed", at=@At("RETURN"))
    private float srps$amberHardness(float original, BlockGetter getter, BlockPos pos) {
        return original > 0 && getter instanceof Level level ? AmberCoating.hardness(level, pos, original) : original;
    }
}
