package net.luoshu.srps.neoforge.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 调整侵蚀中的正向回血，并将服务端实际血量差值送入事件入口。
@Mixin(LivingEntity.class)
public abstract class LivingHealthChangeMixin {
    @Unique private float srps$healthBefore;
    @ModifyVariable(method="setHealth",at=@At("HEAD"),argsOnly=true)
    private float srps$erosionHealth(float health) {
        return (Object)this instanceof ServerPlayer player?net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion.adjustHealth(player,health):health;
    }
    @Inject(method="setHealth",at=@At("HEAD"))
    private void srps$beforeHealth(float health,CallbackInfo ci) {
        if((Object)this instanceof ServerPlayer player)srps$healthBefore=player.getHealth();
    }
    @Inject(method="setHealth",at=@At("RETURN"))
    private void srps$afterHealth(float health,CallbackInfo ci) {
        if((Object)this instanceof ServerPlayer player)net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents.healthChanged(player,srps$healthBefore,player.getHealth());
    }
}
