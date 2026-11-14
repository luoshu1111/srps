package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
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
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;

// 按侵蚀阶段在局部表面包裹裂缝，缓存落点并跟随模型顶点动画。
@net.neoforged.fml.common.EventBusSubscriber(modid="srps",value=net.neoforged.api.distmarker.Dist.CLIENT)
public final class ErosionCrackLayer<T extends LivingEntity,M extends EntityModel<T>> extends RenderLayer<T,M> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("srps:textures/entities/erosion_crack.png");
    public static final ModelResourceLocation BRANCH_MODEL=ModelResourceLocation.standalone(ResourceLocation.parse("srps:entity/erosion_branch"));
    private static final class BranchGlow {
        private static final RenderType SKIN=batch("srps_erosion_skin",RenderType.entityTranslucentEmissive(TEXTURE));
        private static final RenderType SOLID=batch("srps_erosion_branch",RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        private static final RenderType TYPE=RenderType.create("srps_branch_glow",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,65536,true,true,
            RenderType.CompositeState.builder()
                .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                .setTextureState(new RenderStateShard.TextureStateShard(TextureAtlas.LOCATION_BLOCKS,false,false))
                .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                .setCullState(RenderStateShard.CULL)
                .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                .setOverlayState(RenderStateShard.OVERLAY).createCompositeState(false));
    }
    private final WeakHashMap<T,CachedPatches> cache=new WeakHashMap<>();
    private final SurfaceVertices vertices=new SurfaceVertices();
    private final SurfaceVertices bodyVertices=new SurfaceVertices();
    private final PoseStack[] branchPoses=new PoseStack[4];
    private static BakedModel branchModel;
    private static ErosionBranchMesh solidBranch,translucentBranch,simpleOutline;
    private static ErosionBranchClearance clearance;
    private static long growthNanos=1_000_000;
    private static int growthAttempts=16;
    private static boolean worldPass;
    private static final java.util.HashSet<Integer> detailedEntities=new java.util.HashSet<>();
    private static final class CachedPatches {
        final Object model;
        final BakedModel branch;
        final long topology;
        final ErosionCrackPatch[] patches=new ErosionCrackPatch[4];
        ErosionCrackPatch.Mesh mesh;
        ErosionCrackPatch.Mesh.Search search;
        CachedPatches(Object model,long topology) {this.model=model;this.topology=topology;branch=branchModel;}
    }
    private static RenderType batch(String name,RenderType source) {
        return new RenderType(name,source.format(),source.mode(),65536,source.affectsCrumbling(),source.sortOnUpload(),
            source::setupRenderState,source::clearRenderState) {
            @Override public java.util.Optional<RenderType> outline() {return source.outline();}
        };
    }
    public static void registerBuffers(net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(BranchGlow.SOLID);
        event.registerRenderBuffer(BranchGlow.SKIN);
        event.registerRenderBuffer(BranchGlow.TYPE);
    }
    public static void shaders(net.neoforged.neoforge.client.event.RegisterShadersEvent event) throws java.io.IOException {
        ErosionBranchGpu.shaders(event);
    }
    @net.neoforged.bus.api.SubscribeEvent
    public static void frame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
        growthNanos=1_000_000;growthAttempts=16;worldPass=false;ErosionBranchGpu.reset();
        detailedEntities.clear();var minecraft=Minecraft.getInstance();
        if(minecraft.level==null)return;
        var camera=minecraft.gameRenderer.getMainCamera().getPosition();
        var nearest=new java.util.PriorityQueue<LivingEntity>(17,java.util.Comparator
            .<LivingEntity>comparingDouble(entity -> entity.position().distanceToSqr(camera)).thenComparingInt(LivingEntity::getId).reversed());
        for(var entity:minecraft.level.entitiesForRendering())if(entity instanceof LivingEntity living && !living.isInvisible() && !living.isSpectator()
            && living.hasData(SrpsPathData.EROSION_STAGE) && living.getData(SrpsPathData.EROSION_STAGE)>0 && living.position().distanceToSqr(camera)<256) {
            nearest.add(living);if(nearest.size()>16)nearest.poll();
        }
        for(var entity:nearest)detailedEntities.add(entity.getId());
    }
    @net.neoforged.bus.api.SubscribeEvent
    public static void renderStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if(event.getStage()==net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS)worldPass=true;
        if(event.getStage()!=net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES)return;
        worldPass=false;
        ErosionBranchGpu.render();
        Minecraft.getInstance().renderBuffers().bufferSource().endBatch(BranchGlow.SOLID);
    }
    static int visibleBranches(int stage,double distanceSquared) {
        return distanceSquared>=4096?0:distanceSquared>=1024?Math.min(stage,1):distanceSquared>=256?Math.min(stage,2):stage;
    }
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
        var minecraft=Minecraft.getInstance();
        double distance=minecraft.gameRenderer.getMainCamera().getPosition().distanceToSqr(entity.position());
        int visible=worldPass?visibleBranches(stage,distance):stage;
        if(visible==0)return;
        var model=getParentModel();capture(model,pose,vertices,light);
        if(vertices.count==0 || vertices.count%4!=0)return;
        var branch=minecraft.getModelManager().getModel(BRANCH_MODEL);
        if(branchModel!=branch) {
            branchModel=branch;clearance=new ErosionBranchClearance(branch);
            var quads=branch.getQuads(null,null,RandomSource.create(42));
            solidBranch=new ErosionBranchMesh(quads.stream().filter(quad -> quad.getTintIndex()!=1).toList());
            translucentBranch=new ErosionBranchMesh(quads.stream().filter(quad -> quad.getTintIndex()==1).toList());
            simpleOutline=quads.stream().filter(quad -> quad.getTintIndex()==1).findFirst()
                .map(quad -> ErosionBranchMesh.outlineLod(clearance.outlines,quad.getSprite())).orElse(translucentBranch);
            ErosionBranchGpu.upload(solidBranch);
        }
        var cached=cache.get(entity);
        if(cached==null || cached.model!=model || cached.topology!=vertices.topology || cached.branch!=branch) {
            cached=new CachedPatches(model,vertices.topology);
            cache.put(entity,cached);
        }
        int slot=0;
        while(slot<visible && cached.patches[slot]!=null)slot++;
        if(slot<visible && growthNanos>0 && growthAttempts>0) {
            long started=System.nanoTime();growthAttempts--;
            bodyVertices.clear();model.renderToBuffer(pose,bodyVertices,light,OverlayTexture.NO_OVERLAY,-1);
            var body=ErosionBranchClearance.boxes(bodyVertices);var bodyCenter=ErosionBranchClearance.bodyCenter(body);
            var occupied=new ArrayList<ErosionBranchClearance.Growth>();var id=entity.getUUID();
            long seed=id.getMostSignificantBits()^id.getLeastSignificantBits();
            if(cached.mesh==null)cached.mesh=new ErosionCrackPatch.Mesh(vertices,new Matrix4f(pose.last().pose()).invert());
            if(cached.search==null)cached.search=cached.mesh.new Search(seed,slot);
            for(int i=0;i<slot;i++) {
                var patch=cached.patches[i];var placement=patch.grownBranchPose(vertices);
                if(placement!=null)occupied.add(patch.reserve(clearance,placement));
            }
            cached.patches[slot]=cached.search.advance(patch -> patch.clearBranchPose(vertices,clearance,body,occupied,bodyCenter)!=null);
            if(cached.patches[slot]!=null)cached.search=null;
            growthNanos-=System.nanoTime()-started;
        }
        var output=buffers.getBuffer(BranchGlow.SKIN);
        int frame=(entity.tickCount/2)&7;
        for(int i=0;i<visible;i++)branchPoses[i]=cached.patches[i]==null?null:cached.patches[i].drawGrown(vertices,output,frame);
        var branchOutput=buffers.getBuffer(BranchGlow.SOLID);
        boolean gpu=worldPass && buffers==minecraft.renderBuffers().bufferSource() && ErosionBranchGpu.available();
        for(int i=0;i<visible;i++) {
            var branchPose=branchPoses[i];
            if(branchPose!=null) {
                if(gpu)ErosionBranchGpu.add(branchPose.last(),light);
                else solidBranch.render(branchPose.last(),branchOutput,light);
            }
        }
        var glowOutput=buffers.getBuffer(BranchGlow.TYPE);
        var outline=!worldPass || distance<256 && detailedEntities.contains(entity.getId())?translucentBranch:simpleOutline;
        for(int i=0;i<visible;i++) {
            var branchPose=branchPoses[i];
            if(branchPose!=null)outline.render(branchPose.last(),glowOutput,light);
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
