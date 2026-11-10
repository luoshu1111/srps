package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityMovement;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 只接收原版已校验通过的玩家与载具运动。
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMovementMixin {
    @Inject(method="setKnownMovement",at=@At("HEAD"))
    private void srps$accepted(Vec3 movement,CallbackInfo ci) {
        PathAbilityMovement.accepted((ServerPlayer)(Object)this,movement);
    }
}
