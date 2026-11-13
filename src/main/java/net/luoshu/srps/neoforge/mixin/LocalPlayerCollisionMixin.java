package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 穿透期间关闭客户端脱离方块的推力，保留原版遮挡渲染。
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerCollisionMixin {
    @Inject(method="move",at=@At("HEAD"),cancellable=true)
    private void srps$possessionMove(net.minecraft.world.entity.MoverType type,net.minecraft.world.phys.Vec3 movement,CallbackInfo ci) {
        var player=(LocalPlayer)(Object)this;
        if(net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion.terminal(player)) {
            player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);ci.cancel();
        }
    }
    @Inject(method="moveTowardsClosestSpace",at=@At("HEAD"),cancellable=true)
    private void srps$escape(double x,double z,CallbackInfo ci) {
        if(PhasingEntities.active((LocalPlayer)(Object)this))ci.cancel();
    }
}
