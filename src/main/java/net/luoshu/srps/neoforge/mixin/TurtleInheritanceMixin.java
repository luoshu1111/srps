package net.luoshu.srps.neoforge.mixin;
import net.luoshu.srps.neoforge.path.propagation.PropagationExclusiveTalents;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
// 在海龟受孕前保存玩家与双亲的遗传来源。
@Mixin(targets="net.minecraft.world.entity.animal.Turtle$TurtleBreedGoal")
public abstract class TurtleInheritanceMixin extends BreedGoal {
    protected TurtleInheritanceMixin(Animal animal,double speed) {super(animal,speed);}
    @Inject(method="breed",at=@At("HEAD"))
    private void srps$pregnant(CallbackInfo ci) {
        if(partner!=null)PropagationExclusiveTalents.pregnant(animal,partner,animal.getLoveCause()!=null?animal.getLoveCause():partner.getLoveCause());
    }
}
