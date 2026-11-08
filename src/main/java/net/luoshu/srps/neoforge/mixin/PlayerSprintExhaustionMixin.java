package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.path.trailblaze.TrailblazeTalents;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

// 定向调整疾跑跳跃产生的耗竭，普通跳跃仍沿用原版。
@Mixin(Player.class)
public abstract class PlayerSprintExhaustionMixin {
    @ModifyArg(method = "jumpFromGround", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/player/Player;causeFoodExhaustion(F)V"), index = 0)
    private float srps$sprintJumpExhaustion(float exhaustion) {
        return TrailblazeTalents.sprintExhaustion((Player) (Object) this, exhaustion);
    }
}
