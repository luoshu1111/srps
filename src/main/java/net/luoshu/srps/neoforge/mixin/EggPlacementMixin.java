package net.luoshu.srps.neoforge.mixin;
import net.luoshu.srps.neoforge.path.propagation.PropagationExclusiveTalents;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
// 在原版卵放置完成后把母体待产记录移交维度存档。
@Mixin(ServerLevel.class)
public abstract class EggPlacementMixin {
    @Inject(method="gameEvent",at=@At("HEAD"))
    private void srps$egg(Holder<GameEvent> event,Vec3 pos,GameEvent.Context context,CallbackInfo ci) {
        PropagationExclusiveTalents.placed((ServerLevel)(Object)this,event,pos,context);
    }
}
