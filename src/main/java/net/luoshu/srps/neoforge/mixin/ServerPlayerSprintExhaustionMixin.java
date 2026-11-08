package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.path.trailblaze.TrailblazeTalents;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

// 只拦截疾跑统计分支的耗竭调用，保留游泳等其他消耗。
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerSprintExhaustionMixin {
    @ModifyArg(method = "checkMovementStatistics", slice = @Slice(
        from = @At(value = "FIELD", target = "Lnet/minecraft/stats/Stats;SPRINT_ONE_CM:Lnet/minecraft/resources/ResourceLocation;"),
        to = @At(value = "FIELD", target = "Lnet/minecraft/stats/Stats;CROUCH_ONE_CM:Lnet/minecraft/resources/ResourceLocation;")),
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V", ordinal = 0), index = 0)
    private float srps$sprintMovementExhaustion(float exhaustion) {
        return TrailblazeTalents.sprintExhaustion((ServerPlayer) (Object) this, exhaustion);
    }
}
