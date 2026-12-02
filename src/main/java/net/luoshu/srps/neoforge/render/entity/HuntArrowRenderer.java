package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.luoshu.srps.neoforge.entity.misc.HuntArrow;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;

public final class HuntArrowRenderer extends EntityRenderer<HuntArrow> {
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("srps:textures/entity/hunt_arrow.png");
    private static final RenderType MATERIAL = NeoForgeRenderTypes.getUnlitTranslucent(TEXTURE);

    public HuntArrowRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public ResourceLocation getTextureLocation(HuntArrow arrow) { return TEXTURE; }

    @Override public void render(HuntArrow arrow, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partialTick, arrow.yRotO, arrow.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partialTick, arrow.xRotO, arrow.getXRot())));
        var buffer = buffers.getBuffer(MATERIAL);
        for (int side = 0; side < 2; side++) {
            var face = pose.last();
            vertex(buffer, face, 0, .09F, -.34F, 0, 0);
            vertex(buffer, face, 0, .09F,  .34F, 1, 0);
            vertex(buffer, face, 0,-.09F,  .34F, 1, .5625F);
            vertex(buffer, face, 0,-.09F, -.34F, 0, .5625F);
            if (side == 0) pose.mulPose(Axis.ZP.rotationDegrees(90));
        }
        var cap = pose.last();
        vertex(buffer, cap, 0, .04F, -.24F, .50F, .20F);
        vertex(buffer, cap, .04F, 0, -.24F, .55F, .28F);
        vertex(buffer, cap, 0, -.04F, -.24F, .50F, .34F);
        vertex(buffer, cap, -.04F, 0, -.24F, .45F, .28F);
        pose.popPose();
        super.render(arrow, yaw, partialTick, pose, buffers, light);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v) {
        buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
