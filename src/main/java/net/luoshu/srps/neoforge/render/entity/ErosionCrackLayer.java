package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;

// 按侵蚀阶段在局部表面包裹裂缝，缓存落点并跟随模型顶点动画。
public final class ErosionCrackLayer<T extends LivingEntity,M extends EntityModel<T>> extends RenderLayer<T,M> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("srps:textures/entities/erosion_crack.png");
    public static final ModelResourceLocation BRANCH_MODEL=ModelResourceLocation.standalone(ResourceLocation.parse("srps:entity/erosion_branch"));
    private final WeakHashMap<T,CachedPatches> cache=new WeakHashMap<>();
    private final SurfaceVertices vertices=new SurfaceVertices();
    private final SurfaceVertices bodyVertices=new SurfaceVertices();
    private BakedModel branchModel;
    private ErosionBranchClearance clearance;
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
        var model=getParentModel();capture(model,pose,vertices,light);
        if(vertices.count==0 || vertices.count%4!=0)return;
        var minecraft=Minecraft.getInstance();var branch=minecraft.getModelManager().getModel(BRANCH_MODEL);
        if(branchModel!=branch) {branchModel=branch;clearance=new ErosionBranchClearance(branch);cache.clear();}
        var cached=cache.get(entity);
        if(cached==null || cached.model()!=model || cached.topology()!=vertices.topology) {
            cached=new CachedPatches(model,vertices.topology,new ErosionCrackPatch[4]);
            cache.put(entity,cached);
        }
        boolean growing=false;
        for(int i=0;i<stage;i++)growing|=cached.patches()[i]==null;
        if(growing) {
            bodyVertices.clear();model.renderToBuffer(pose,bodyVertices,light,OverlayTexture.NO_OVERLAY,-1);
            var body=ErosionBranchClearance.boxes(bodyVertices);var bodyCenter=ErosionBranchClearance.bodyCenter(body);
            var occupied=new ArrayList<ErosionBranchClearance.Growth>();var id=entity.getUUID();
            long seed=id.getMostSignificantBits()^id.getLeastSignificantBits();
            var mesh=new ErosionCrackPatch.Mesh(vertices,new Matrix4f(pose.last().pose()).invert());
            for(int i=0;i<stage;i++) {
                if(cached.patches()[i]==null)cached.patches()[i]=mesh.scatter(seed,i,
                    patch -> patch.clearBranchPose(vertices,clearance,body,occupied,bodyCenter)!=null);
                var patch=cached.patches()[i];var placement=patch.grownBranchPose(vertices);
                if(placement!=null)occupied.add(patch.reserve(clearance,placement));
            }
        }
        var branchPoses=new PoseStack[stage];
        var output=buffers.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        int frame=(entity.tickCount/2)&7;
        for(int i=0;i<stage;i++)branchPoses[i]=cached.patches()[i].drawGrown(vertices,output,frame);
        var branchOutput=buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        for(int i=0;i<stage;i++) {
            var branchPose=branchPoses[i];
            if(branchPose!=null)minecraft.getBlockRenderer().getModelRenderer().renderModel(branchPose.last(),branchOutput,null,branch,1,1,1,light,OverlayTexture.NO_OVERLAY);
        }
    }
    static void capture(EntityModel<?> model,PoseStack pose,SurfaceVertices vertices,int light) {
        vertices.clear();
        if(!(model instanceof PlayerModel<?> player)) {
            model.renderToBuffer(pose,vertices,light,OverlayTexture.NO_OVERLAY,-1);return;
        }
        ModelPart[] hidden={player.head,player.hat,player.jacket.visible?player.body:player.jacket,
            player.leftSleeve.visible?player.leftArm:player.leftSleeve,player.rightSleeve.visible?player.rightArm:player.rightSleeve,
            player.leftPants.visible?player.leftLeg:player.leftPants,player.rightPants.visible?player.rightLeg:player.rightPants};
        boolean[] visible=new boolean[hidden.length];
        for(int i=0;i<hidden.length;i++) {visible[i]=hidden[i].visible;hidden[i].visible=false;}
        try {model.renderToBuffer(pose,vertices,light,OverlayTexture.NO_OVERLAY,-1);}
        finally {for(int i=0;i<hidden.length;i++)hidden[i].visible=visible[i];}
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
