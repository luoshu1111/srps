package net.luoshu.srps.neoforge.mixin;

import java.util.ArrayDeque;
import net.luoshu.srps.neoforge.path.abundance.AbundanceExclusiveTalents;
import net.luoshu.srps.neoforge.path.general.talent.ExclusiveTalents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 在治疗真正应用后读取生命差值，并在入口保存次生治疗标记。
@Mixin(LivingEntity.class)
public abstract class AbundanceActualHealMixin {
    @Unique private ArrayDeque<float[]> srps$heals;
    @Inject(method="heal",at=@At("HEAD"))
    private void srps$beforeHeal(float amount,CallbackInfo ci) {
        if((Object)this instanceof ServerPlayer player) {
            if(srps$heals==null)srps$heals=new ArrayDeque<>();
            srps$heals.push(new float[]{player.getHealth(),ExclusiveTalents.isSecondary()?1:0});
        }
    }
    @Inject(method="heal",at=@At("RETURN"))
    private void srps$afterHeal(float amount,CallbackInfo ci) {
        if((Object)this instanceof ServerPlayer player && srps$heals!=null && !srps$heals.isEmpty()) {
            float[] sample=srps$heals.pop();float actual=player.getHealth()-sample[0];
            if(sample[1]==0 && actual>0 && Float.isFinite(actual))AbundanceExclusiveTalents.healed(player,actual);
        }
    }
}
