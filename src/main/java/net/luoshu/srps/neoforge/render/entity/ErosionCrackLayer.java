package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;

// 按侵蚀阶段在局部表面包裹裂缝，缓存落点并跟随模型顶点动画。
public final class ErosionCrackLayer<T extends LivingEntity,M extends EntityModel<T>> extends RenderLayer<T,M> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("srps:textures/entities/erosion_crack.png");
    private final WeakHashMap<T,CachedPatches> cache=new WeakHashMap<>();
    private final SurfaceVertices vertices=new SurfaceVertices();
    private record CachedPatches(Object model,long topology,ErosionCrackPatch[] patches) {}
    private ErosionCrackLayer(RenderLayerParent<T,M> parent) {super(parent);}
    public static void attach(EntityRenderer<?> renderer) {
        if(renderer instanceof LivingEntityRenderer<?,?> living)attachLiving(living);
    }
    private static <T extends LivingEntity,M extends EntityModel<T>> void attachLiving(LivingEntityRenderer<T,M> renderer) {
        renderer.addLayer(new ErosionCrackLayer<>(renderer));
    }
    @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,T entity,float swing,float amount,float partialTick,float age,float yaw,float pitch) {
        if(entity.isInvisible() || entity.isSpectator() || !entity.hasData(SrpsPathData.EROSION_STAGE))return;
        int stage=Math.clamp(entity.getData(SrpsPathData.EROSION_STAGE),0,4);
        if(stage==0)return;
        var model=getParentModel();vertices.clear();
        model.renderToBuffer(pose,vertices,light,OverlayTexture.NO_OVERLAY,-1);
        if(vertices.count==0 || vertices.count%4!=0)return;
        var cached=cache.get(entity);
        if(cached==null || cached.model()!=model || cached.topology()!=vertices.topology) {
            var id=entity.getUUID();
            var mesh=new ErosionCrackPatch.Mesh(vertices,new Matrix4f(pose.last().pose()).invert());
            cached=new CachedPatches(model,vertices.topology,mesh.scatter(id.getMostSignificantBits()^id.getLeastSignificantBits()));
            cache.put(entity,cached);
        }
        var output=buffers.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        int frame=(entity.tickCount/2)&7;
        for(int i=0;i<stage;i++)cached.patches()[i].draw(vertices,output,frame);
    }

    static final class SurfaceVertices implements VertexConsumer {
        float[] data=new float[768];
        int count;
        long topology;
        void clear() {count=0;topology=1;}
        @Override public VertexConsumer addVertex(float x,float y,float z) {
            int offset=count++*6;
            if(offset+6>data.length)data=Arrays.copyOf(data,data.length*2);
            data[offset]=x;data[offset+1]=y;data[offset+2]=z;
            data[offset+3]=data[offset+4]=data[offset+5]=0;
            topology=31*topology+count;
            return this;
        }
        @Override public VertexConsumer setNormal(float x,float y,float z) {
            int offset=(count-1)*6;
            data[offset+3]=x;data[offset+4]=y;data[offset+5]=z;
            return this;
        }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) {return this;}
        @Override public VertexConsumer setUv(float u,float v) {
            topology=31*topology+Float.floatToIntBits(u);topology=31*topology+Float.floatToIntBits(v);return this;
        }
        @Override public VertexConsumer setUv1(int u,int v) {return this;}
        @Override public VertexConsumer setUv2(int u,int v) {return this;}
    }
}
