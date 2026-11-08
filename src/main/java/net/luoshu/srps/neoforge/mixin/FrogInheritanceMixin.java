package net.luoshu.srps.neoforge.mixin;
import net.luoshu.srps.neoforge.path.propagation.PropagationExclusiveTalents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.frog.Frog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
// 在真实青蛙受孕时保留亲本遗传，不生成成年青蛙替身。
@Mixin(Frog.class)
public abstract class FrogInheritanceMixin {
    @Inject(method="spawnChildFromBreeding",at=@At("HEAD"))
    private void srps$pregnant(ServerLevel level,Animal mate,CallbackInfo ci) {
        var self=(Frog)(Object)this;var player=self.getLoveCause()!=null?self.getLoveCause():mate.getLoveCause();
        PropagationExclusiveTalents.pregnant(self,mate,player);
    }
}
