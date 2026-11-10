package net.luoshu.srps.neoforge.mixin;

import java.util.Set;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityMovement;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 传送清除运动样本，仅对仍生效的能力豁免原版悬空计时。
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerMovementConnectionMixin {
    @Shadow public ServerPlayer player;
    @Shadow private boolean clientIsFloating;
    @Inject(method="tick",at=@At("HEAD"))
    private void srps$flight(CallbackInfo ci) {
        if(PathAbilityMovement.authorizedFlight(player))clientIsFloating=false;
    }
    @Inject(method="teleport(DDDFFLjava/util/Set;)V",at=@At("HEAD"))
    private void srps$teleport(double x,double y,double z,float yaw,float pitch,Set<RelativeMovement> relative,CallbackInfo ci) {
        PathAbilityMovement.clear(player);
    }
}
