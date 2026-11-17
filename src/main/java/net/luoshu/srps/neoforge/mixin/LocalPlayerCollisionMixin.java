package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerCollisionMixin {
    @Inject(method="move",at=@At("HEAD"),cancellable=true)
    private void srps$possessionMove(MoverType type,Vec3 movement,CallbackInfo ci) {
        var player=(LocalPlayer)(Object)this;
        if(AbundanceErosion.terminal(player)) {
            player.setDeltaMovement(Vec3.ZERO);ci.cancel();
        }
    }
    @Inject(method="moveTowardsClosestSpace",at=@At("HEAD"),cancellable=true)
    private void srps$escape(double x,double z,CallbackInfo ci) {
        if(PhasingEntities.active((LocalPlayer)(Object)this))ci.cancel();
    }
}
