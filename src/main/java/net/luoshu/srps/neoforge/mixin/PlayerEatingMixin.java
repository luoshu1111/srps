package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.path.voracity.VoracityTalents;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 只放行贪饕前置天赋的饱食度检查，物品消耗仍由原版执行。
@Mixin(Player.class)
public abstract class PlayerEatingMixin {
    @Inject(method="canEat",at=@At("RETURN"),cancellable=true)
    private void srps$voracityCanEat(boolean ignoreHunger,CallbackInfoReturnable<Boolean> result) {
        if(!result.getReturnValue() && VoracityTalents.canAlwaysEat((Player)(Object)this))result.setReturnValue(true);
    }
}
