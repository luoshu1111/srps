package net.luoshu.srps.neoforge.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 读取服务端玩家血量写入前后的实际差值，不修改原版结算。
@Mixin(LivingEntity.class)
public abstract class LivingHealthChangeMixin {
    @Unique private float srps$healthBefore;
    @Inject(method="setHealth",at=@At("HEAD"))
    private void srps$beforeHealth(float health,CallbackInfo ci) {
        if((Object)this instanceof ServerPlayer player)srps$healthBefore=player.getHealth();
    }
    @Inject(method="setHealth",at=@At("RETURN"))
    private void srps$afterHealth(float health,CallbackInfo ci) {
        if((Object)this instanceof ServerPlayer player)net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents.healthChanged(player,srps$healthBefore,player.getHealth());
    }
}
