package net.luoshu.srps.neoforge.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion;
import net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents;

@Mixin(LivingEntity.class)
public abstract class LivingHealthChangeMixin {
    @Unique private float srps$healthBefore;
    @ModifyVariable(method="setHealth",at=@At("HEAD"),argsOnly=true)
    private float srps$erosionHealth(float health) {
        return (Object)this instanceof ServerPlayer player?AbundanceErosion.adjustHealth(player,health):health;
    }
    @Inject(method="setHealth",at=@At("HEAD"))
    private void srps$beforeHealth(float health,CallbackInfo ci) {
        if((Object)this instanceof ServerPlayer player)srps$healthBefore=player.getHealth();
    }
    @Inject(method="setHealth",at=@At("RETURN"))
    private void srps$afterHealth(float health,CallbackInfo ci) {
        if((Object)this instanceof ServerPlayer player)BuiltinAbilityEvents.healthChanged(player,srps$healthBefore,player.getHealth());
    }
}
