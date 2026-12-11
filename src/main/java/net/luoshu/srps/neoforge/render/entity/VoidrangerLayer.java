package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import net.minecraft.world.entity.Entity;
import net.luoshu.srps.neoforge.system.path.destruction.Ravage;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public final class VoidrangerLayer<T extends LivingEntity,M extends EntityModel<T>> extends RenderLayer<T,M> {
    private static final ResourceLocation STRIPES=ResourceLocation.parse("srps:textures/entity/voidranger_stripes.png");
    public static final RenderType OVERLAY=RenderType.entityCutoutNoCullZOffset(STRIPES,false);

    public static <E extends Entity> MultiBufferSource customModelBuffers(EntityRenderer<E> renderer,E entity,MultiBufferSource buffers) {
        if(renderer instanceof LivingEntityRenderer<?,?> || !(entity instanceof LivingEntity living)
            || living.isInvisible() || !Ravage.isVoidranger(living))return buffers;
        var skin=renderer.getTextureLocation(entity);
        return type -> {
            var vertices=buffers.getBuffer(type);
            if(type!=RenderType.entityCutoutNoCull(skin) && type!=RenderType.entityDecal(skin)
                && type!=RenderType.entityCutout(skin) && type!=RenderType.entitySolid(skin)
                && type!=RenderType.entityTranslucent(skin) && type!=RenderType.entityTranslucentCull(skin))return vertices;
            return VertexMultiConsumer.create(vertices,buffers.getBuffer(OVERLAY));
        };
    }
    private VoidrangerLayer(RenderLayerParent<T,M> parent) {super(parent);}
    public static void attach(EntityRenderer<?> renderer) {
        if(renderer instanceof LivingEntityRenderer<?,?> living)attachLiving(living);
    }
    private static <T extends LivingEntity,M extends EntityModel<T>> void attachLiving(LivingEntityRenderer<T,M> renderer) {
        renderer.addLayer(new VoidrangerLayer<>(renderer));
    }
    @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,T entity,float swing,float amount,float partialTick,float age,float yaw,float pitch) {
        if(!entity.isInvisible() && Ravage.isVoidranger(entity))
            getParentModel().renderToBuffer(pose,buffers.getBuffer(OVERLAY),light,OverlayTexture.NO_OVERLAY);
    }
}
