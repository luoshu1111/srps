package net.luoshu.srps.neoforge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.luoshu.srps.neoforge.system.path.elation.EntityResize;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.luoshu.srps.neoforge.render.entity.VoidrangerLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityResizeRenderMixin {
    @WrapOperation(method="render", at=@At(value="INVOKE", target="Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private <T extends Entity> void srps$resizeModel(EntityRenderer<T> renderer, T entity, float yaw, float tick, PoseStack pose,
                                  MultiBufferSource buffers, int light, Operation<Void> original) {
        float scale = entity instanceof LivingEntity || entity instanceof TransfiguredBlockEntity ? 1 : (float)EntityResize.applied(entity);
        if (scale != 1) {
            pose.pushPose();
            pose.scale(scale, scale, scale);
        }
        original.call(renderer, entity, yaw, tick, pose, VoidrangerLayer.customModelBuffers(renderer,entity,buffers), light);
        if (scale != 1) pose.popPose();
    }
}
