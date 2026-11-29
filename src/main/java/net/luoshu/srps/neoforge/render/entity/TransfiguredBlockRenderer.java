package net.luoshu.srps.neoforge.render.entity;

import net.minecraft.core.SectionPos;
import it.unimi.dsi.fastutil.HashCommon;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.minecraft.client.*;
import net.minecraft.client.resources.model.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.event.*;
import org.joml.Vector3f;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public class TransfiguredBlockRenderer extends EntityRenderer<TransfiguredBlockEntity> {
    private static final long[] revisions=new long[4096];
    private static long generation;
    private static final long[] samplePositions=new long[8192];
    private static final int[] sampleLights=new int[8192],sampleFrames=new int[8192];
    private static int frame;
    private static net.minecraft.world.level.Level sampleLevel;
    private static final BlockState[] sampleStates=new BlockState[8192];
    private static int sectionSlot(int x,int y,int z) {
        return (int)HashCommon.mix(SectionPos.asLong(x,y,z)) & (revisions.length-1);
    }
    public static void sectionChanged(int x,int y,int z) {revisions[sectionSlot(x,y,z)]=++generation;frame++;}
    public static void resetLighting() {Arrays.fill(revisions,++generation);frame++;sampleLevel=null;StationaryBlockBatch.clear();}
    private static long revision(BlockPos pos) {
        long revision=0;
        for(int x=(pos.getX()-1)>>4;x<=(pos.getX()+1)>>4;x++)
            for(int y=(pos.getY()-1)>>4;y<=(pos.getY()+1)>>4;y++)
                for(int z=(pos.getZ()-1)>>4;z<=(pos.getZ()+1)>>4;z++)
                    revision=Math.max(revision,revisions[sectionSlot(x,y,z)]);
        return revision;
    }
    private static final Map<RenderType,RenderType> BATCHES=batches();
    private final EntityRendererProvider.Context context;
    private final WeakHashMap<TransfiguredBlockEntity,CachedParts> cache=new WeakHashMap<>();
    private record CachedParts(CompoundTag appearance,BlockState state,CachedPart root,CachedPart partner) {}
    private static final class CachedPart {
        final BlockEntity blockEntity;
        final ArrayList<Mesh> meshes=new ArrayList<>();
        long tick=Long.MIN_VALUE;
        BlockPos pos;
        final BlockState[] neighbours=new BlockState[27];
        final int[] lights=new int[27];
        final BlockPos.MutableBlockPos sample=new BlockPos.MutableBlockPos();
        boolean stationaryModel;
        int tint;
        boolean ao,dynamic;
        long revision=-1;
        GraphicsStatus graphics;
        CachedPart(BlockEntity blockEntity) {this.blockEntity=blockEntity;}
    }
    static final class Mesh implements VertexConsumer {
        final RenderType type;
        float[] vertices=new float[32*8];
        int[] attributes=new int[32*3];
        int size,version;
        TransfiguredMeshBatch batch;
        final Vector3f transformed=new Vector3f();
        Mesh(RenderType type) {this.type=type;}
        @Override public VertexConsumer addVertex(float x,float y,float z) {
            if((size+1)*8>vertices.length) {
                vertices=Arrays.copyOf(vertices,vertices.length*2);attributes=Arrays.copyOf(attributes,attributes.length*2);
            }
            int at=size++*8;vertices[at]=x;vertices[at+1]=y;vertices[at+2]=z;return this;
        }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) {attributes[(size-1)*3]=(a<<24)|(r<<16)|(g<<8)|b;return this;}
        @Override public VertexConsumer setUv(float u,float v) {int at=(size-1)*8;vertices[at+3]=u;vertices[at+4]=v;return this;}
        @Override public VertexConsumer setUv1(int u,int v) {attributes[(size-1)*3+1]=(v<<16)|(u&65535);return this;}
        @Override public VertexConsumer setUv2(int u,int v) {attributes[(size-1)*3+2]=(v<<16)|(u&65535);return this;}
        @Override public VertexConsumer setNormal(float x,float y,float z) {
            int at=(size-1)*8;vertices[at+5]=x;vertices[at+6]=y;vertices[at+7]=z;return this;
        }
        void render(PoseStack.Pose pose,VertexConsumer out) {
            for(int i=0;i<size;i++) {
                int v=i*8,a=i*3;
                pose.pose().transformPosition(vertices[v],vertices[v+1],vertices[v+2],transformed);
                float x=transformed.x,y=transformed.y,z=transformed.z;
                pose.transformNormal(vertices[v+5],vertices[v+6],vertices[v+7],transformed);
                out.addVertex(x,y,z,attributes[a],vertices[v+3],vertices[v+4],attributes[a+1],attributes[a+2],
                    transformed.x,transformed.y,transformed.z);
            }
        }
    }
    private final long[] probePositions=new long[8192],probeRevisions=new long[8192];
    private final int[] probeLights=new int[8192];
    private int probe(TransfiguredBlockEntity entity,BlockPos pos) {
        int slot=entity.getId() & (probeLights.length-1);
        long key=pos.asLong(),revision=revisions[sectionSlot(pos.getX()>>4,pos.getY()>>4,pos.getZ()>>4)];
        if(probeLights[slot]==0 || probePositions[slot]!=key || probeRevisions[slot]!=revision) {
            int sky=entity.level().getBrightness(net.minecraft.world.level.LightLayer.SKY,pos);
            int block=entity.level().getBrightness(net.minecraft.world.level.LightLayer.BLOCK,pos);
            probeLights[slot]=1+(sky<<4 | block);probePositions[slot]=key;probeRevisions[slot]=revision;
        }
        return probeLights[slot]-1;
    }
    @Override protected int getSkyLightLevel(TransfiguredBlockEntity entity,BlockPos pos) {
        return entity.level()==Minecraft.getInstance().level?probe(entity,pos)>>4:super.getSkyLightLevel(entity,pos);
    }
    @Override protected int getBlockLightLevel(TransfiguredBlockEntity entity,BlockPos pos) {
        if(entity.level()!=Minecraft.getInstance().level)return super.getBlockLightLevel(entity,pos);
        return entity.isOnFire()?15:probe(entity,pos)&15;
    }
    public TransfiguredBlockRenderer(EntityRendererProvider.Context context) {super(context);this.context=context;shadowRadius=.5F;}
    private static Map<RenderType,RenderType> batches() {
        var result=new LinkedHashMap<RenderType,RenderType>();
        for(var source:List.of(RenderType.solid(),RenderType.cutoutMipped(),RenderType.cutout(),RenderType.translucentMovingBlock()))
            result.put(source,new RenderType("srps_transfigured_"+result.size(),source.format(),source.mode(),65536,
                source.affectsCrumbling(),source.sortOnUpload(),source::setupRenderState,source::clearRenderState) {
                @Override public Optional<RenderType> outline() {return source.outline();}
            });
        return Collections.unmodifiableMap(result);
    }
    public static void shaders(RegisterShadersEvent event) throws java.io.IOException {TransfiguredMeshBatch.shaders(event);}
    public static void registerBuffers(RegisterRenderBuffersEvent event) {
        BATCHES.values().forEach(event::registerRenderBuffer);
    }
    @SubscribeEvent
    public static void renderStage(RenderLevelStageEvent event) {
        if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
            frame++;
            TransfiguredMeshBatch.begin();
            StationaryBlockBatch.begin(Minecraft.getInstance().level,event.getCamera());
        }
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES)return;
        StationaryBlockBatch.flush();
        TransfiguredMeshBatch.flush();
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
        for(var type:BATCHES.values())if(!type.sortOnUpload())buffers.endBatch(type);
    }
    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {resetLighting();}
    private BlockEntity blockEntity(TransfiguredBlockEntity entity,BlockState state,BlockPos offset,CompoundTag tag) {
        if(!(state.getBlock() instanceof EntityBlock block))return null;
        var result=block.newBlockEntity(entity.blockPosition().offset(offset),state);
        if(result!=null) {result.setLevel(entity.level());result.loadWithComponents(tag,entity.level().registryAccess());}
        return result;
    }
    private boolean environmentChanged(TransfiguredBlockEntity entity,BlockState state,BlockPos pos,CachedPart part) {
        var mc=Minecraft.getInstance();
        int tint=mc.getBlockColors().getColor(state,entity.level(),pos,0);
        boolean ao=Minecraft.useAmbientOcclusion();var graphics=mc.options.graphicsMode().get();
        boolean changed=tint!=part.tint || ao!=part.ao || graphics!=part.graphics;
        long revision=revision(pos);
        if(!changed && !part.dynamic && pos.equals(part.pos) && part.revision==revision)return false;
        if(sampleLevel!=entity.level()) {sampleLevel=entity.level();frame++;}
        part.revision=revision;part.dynamic=false;
        part.tint=tint;part.ao=ao;part.graphics=graphics;int index=0;
        for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++) {
            var at=part.sample.setWithOffset(pos,x,y,z);
            long key=at.asLong();
            int slot=(int)HashCommon.mix(key) & (sampleStates.length-1);
            if(sampleFrames[slot]!=frame || samplePositions[slot]!=key || sampleStates[slot]==null) {
                var sampled=entity.level().getBlockState(at);
                sampleLights[slot]=LevelRenderer.getLightColor(entity.level(),sampled,at);
                sampleStates[slot]=sampled;samplePositions[slot]=key;sampleFrames[slot]=frame;
            }
            var neighbour=sampleStates[slot];int light=sampleLights[slot];
            part.dynamic|=neighbour.getBlock().hasDynamicShape();
            changed|=part.neighbours[index]!=neighbour || part.lights[index]!=light || neighbour.getBlock().hasDynamicShape();
            part.neighbours[index]=neighbour;part.lights[index++]=light;
        }
        return changed;
    }
    @Override public void render(TransfiguredBlockEntity entity,float yaw,float partialTick,PoseStack pose,MultiBufferSource buffers,int light) {
        if(entity.follower())return;
        var appearance=entity.appearance();var parts=cache.get(entity);
        if(parts==null || parts.appearance()!=appearance || parts.state()!=entity.getBlockState()) {
            parts=new CachedParts(appearance,entity.getBlockState(),new CachedPart(blockEntity(entity,entity.getBlockState(),BlockPos.ZERO,appearance.getCompound("blockEntity"))),
                appearance.contains("state")?new CachedPart(blockEntity(entity,entity.partnerState(),entity.partnerOffset(),appearance.getCompound("partnerBlockEntity"))):null);
            cache.put(entity,parts);
        }
        float scale=entity.resizeScale();
        if(scale!=1) {
            pose.pushPose();
            pose.scale(scale,scale,scale);
        }
        renderPart(entity,entity.getBlockState(),BlockPos.ZERO,parts.root(),partialTick,pose,buffers,light);
        if(parts.partner()!=null)renderPart(entity,entity.partnerState(),entity.partnerOffset(),parts.partner(),partialTick,pose,buffers,light);
        if(scale!=1)pose.popPose();
        super.render(entity,yaw,partialTick,pose,buffers,light);
    }
    private void renderPart(TransfiguredBlockEntity entity,BlockState state,BlockPos offset,CachedPart part,float partialTick,PoseStack pose,MultiBufferSource buffers,int light) {
        var blockEntity=part.blockEntity;
        if(state.getRenderShape()==RenderShape.MODEL) {
            var pos=entity.blockPosition().offset(offset);
            if(part.tick!=entity.level().getGameTime() || !pos.equals(part.pos)) {
                var dispatcher=context.getBlockRenderDispatcher();var model=dispatcher.getBlockModel(state);
                var modelClass=model.getClass();
                boolean staticModel=(part.blockEntity==null || part.blockEntity instanceof AmberCrystalBlockEntity) && (modelClass==SimpleBakedModel.class
                    || modelClass==WeightedBakedModel.class || modelClass==MultiPartBakedModel.class);
                boolean changed=!staticModel || environmentChanged(entity,state,pos,part);
                if(changed || !pos.equals(part.pos) && (modelClass!=SimpleBakedModel.class || state.hasOffsetFunction() || blockEntity!=null && !(blockEntity instanceof AmberCrystalBlockEntity))) {
                    long seed=state.getSeed(pos);var random=RandomSource.create(seed);
                    var modelData=blockEntity==null?ModelData.EMPTY:blockEntity.getModelData();
                    var localPose=new PoseStack();int index=0;
                    for(var type:model.getRenderTypes(state,random,modelData)) {
                        var movingType=RenderTypeHelper.getMovingBlockRenderType(type);
                        movingType=BATCHES.getOrDefault(movingType,movingType);
                        if(index>=part.meshes.size())part.meshes.add(new Mesh(movingType));
                        if(part.meshes.get(index).type!=movingType || part.meshes.get(index).batch!=null)part.meshes.set(index,new Mesh(movingType));
                        var mesh=part.meshes.get(index++);mesh.size=0;mesh.version++;
                        dispatcher.getModelRenderer().tesselateBlock(entity.level(),model,state,pos,localPose,mesh,false,
                            random,seed,OverlayTexture.NO_OVERLAY,modelData,type);
                        if(staticModel && type==RenderType.solid() && mesh.size>0)
                            part.meshes.set(index-1,TransfiguredMeshBatch.share(mesh));
                    }
                    part.meshes.subList(index,part.meshes.size()).clear();
                    part.stationaryModel=staticModel && blockEntity==null && !state.hasOffsetFunction() && !part.meshes.isEmpty();
                    for(var mesh:part.meshes)part.stationaryModel&=mesh.size>0 && opaqueBatch(mesh.type);
                }
                part.tick=entity.level().getGameTime();part.pos=pos;
            }
            if(part.stationaryModel && !part.dynamic && entity.xo==entity.getX()
                && entity.yo==entity.getY() && entity.zo==entity.getZ()
                && StationaryBlockBatch.enqueue(entity,offset,part.meshes,pose.last(),buffers))return;
        }
        pose.pushPose();pose.translate(offset.getX()-.5,offset.getY(),offset.getZ()-.5);
        if(state.getRenderShape()==RenderShape.MODEL) {
            draw(part,pose,buffers);
            var modelOffset=state.getOffset(entity.level(),part.pos);
            pose.translate(modelOffset.x*part.meshes.size(),modelOffset.y*part.meshes.size(),modelOffset.z*part.meshes.size());
        }
        if(blockEntity!=null) {
            var renderer=Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
            if(renderer!=null)renderer.render(blockEntity,partialTick,pose,buffers,light,OverlayTexture.NO_OVERLAY);
        }
        pose.popPose();
    }
    private static boolean opaqueBatch(RenderType type) {return type==BATCHES.get(RenderType.solid()) || type==BATCHES.get(RenderType.cutoutMipped()) || type==BATCHES.get(RenderType.cutout());}
    private static void draw(CachedPart part,PoseStack pose,MultiBufferSource buffers) {
        for(var mesh:part.meshes) {
            if(mesh.batch==null || !mesh.batch.enqueue(pose.last(),buffers))mesh.render(pose.last(),buffers.getBuffer(mesh.type));
        }
    }
    @Override public ResourceLocation getTextureLocation(TransfiguredBlockEntity entity) {return TextureAtlas.LOCATION_BLOCKS;}
}
