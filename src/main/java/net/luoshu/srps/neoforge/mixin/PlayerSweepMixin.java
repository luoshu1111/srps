package net.luoshu.srps.neoforge.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion;
import net.luoshu.srps.neoforge.system.path.abundance.ErosionPossession;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public abstract class PlayerSweepMixin {
    @ModifyExpressionValue(method="attack",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<LivingEntity> srps$forwardSweep(List<LivingEntity> targets) {
        var player=(Player)(Object)this;
        if(!AbundanceErosion.terminal(player))return targets;
        return targets.stream().filter(target -> ErosionPossession.inFront(player,target) && player.hasLineOfSight(target)).toList();
    }
}
