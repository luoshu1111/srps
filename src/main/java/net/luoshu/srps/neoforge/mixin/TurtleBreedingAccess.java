package net.luoshu.srps.neoforge.mixin;

import net.minecraft.world.entity.animal.Turtle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

// 为繁育天赋调用原版海龟怀蛋状态，保留后续产卵行为。
@Mixin(Turtle.class)
public interface TurtleBreedingAccess {
    @Invoker("setHasEgg") void srps$setHasEgg(boolean value);
}
