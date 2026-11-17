package net.luoshu.srps.neoforge.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.luoshu.srps.neoforge.client.ErosionDarkness;

@Mixin(LightTexture.class)
public abstract class ErosionLightTextureMixin {
    @Inject(method="getDarknessGamma",at=@At("RETURN"),cancellable=true)
    private void srps$erosionDarkness(float partialTick,CallbackInfoReturnable<Float> callback) {
        float erosion=ErosionDarkness.blend(Minecraft.getInstance().player,partialTick);
        if(erosion>callback.getReturnValue())callback.setReturnValue(erosion);
    }
}
