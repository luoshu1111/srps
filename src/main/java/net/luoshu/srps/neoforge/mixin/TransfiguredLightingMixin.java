package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.render.entity.TransfiguredBlockRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class TransfiguredLightingMixin {
    @Inject(method="setSectionDirty(IIIZ)V",at=@At("HEAD"))
    private void srps$lightingChanged(int x,int y,int z,boolean immediate,CallbackInfo ci) {
        TransfiguredBlockRenderer.sectionChanged(x,y,z);
    }
    @Inject(method="allChanged",at=@At("HEAD"))
    private void srps$resetLighting(CallbackInfo ci) {
        TransfiguredBlockRenderer.resetLighting();
    }
}
