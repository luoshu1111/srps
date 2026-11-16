package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

@net.neoforged.fml.common.EventBusSubscriber(modid="srps",value=net.neoforged.api.distmarker.Dist.CLIENT)
public final class TransfiguredBlockRenderer extends EntityRenderer<TransfiguredBlockEntity> {
    private static final java.util.Map<RenderType,RenderType> BATCHES=batches();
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
        int tint;
        boolean ao;
        net.minecraft.client.GraphicsStatus graphics;
        CachedPart(BlockEntity blockEntity) {this.blockEntity=blockEntity;}
    }
    private static final class Mesh implements VertexConsumer {
        final RenderType type;
        float[] vertices=new float[32*8];
        int[] attributes=new int[32*3];
        int size;
        final org.joml.Vector3f transformed=new org.joml.Vector3f();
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
    public TransfiguredBlockRenderer(EntityRendererProvider.Context context) {super(context);this.context=context;shadowRadius=.5F;}
    private static java.util.Map<RenderType,RenderType> batches() {
        var result=new java.util.LinkedHashMap<RenderType,RenderType>();
        for(var source:java.util.List.of(RenderType.solid(),RenderType.cutoutMipped(),RenderType.cutout(),RenderType.translucentMovingBlock()))
            result.put(source,new RenderType("srps_transfigured_"+result.size(),source.format(),source.mode(),65536,
                source.affectsCrumbling(),source.sortOnUpload(),source::setupRenderState,source::clearRenderState) {
                @Override public java.util.Optional<RenderType> outline() {return source.outline();}
            });
        return java.util.Collections.unmodifiableMap(result);
    }
    public static void registerBuffers(net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent event) {
        BATCHES.values().forEach(event::registerRenderBuffer);
    }
    @net.neoforged.bus.api.SubscribeEvent
    public static void renderStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if(event.getStage()!=net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES)return;
        var buffers=net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource();
        for(var type:BATCHES.values())if(!type.sortOnUpload())buffers.endBatch(type);
    }
    private BlockEntity blockEntity(TransfiguredBlockEntity entity,BlockState state,BlockPos offset,CompoundTag tag) {
        if(!(state.getBlock() instanceof EntityBlock block))return null;
        var result=block.newBlockEntity(entity.blockPosition().offset(offset),state);
        if(result!=null) {result.setLevel(entity.level());result.loadWithComponents(tag,entity.level().registryAccess());}
        return result;
    }
    private boolean environmentChanged(TransfiguredBlockEntity entity,BlockState state,BlockPos pos,CachedPart part) {
        var mc=net.minecraft.client.Minecraft.getInstance();
        int tint=mc.getBlockColors().getColor(state,entity.level(),pos,0);
        boolean ao=net.minecraft.client.Minecraft.useAmbientOcclusion();var graphics=mc.options.graphicsMode().get();
        boolean changed=tint!=part.tint || ao!=part.ao || graphics!=part.graphics;
        part.tint=tint;part.ao=ao;part.graphics=graphics;int index=0;
        for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++) {
            var at=part.sample.setWithOffset(pos,x,y,z);var neighbour=entity.level().getBlockState(at);
            int light=net.minecraft.client.renderer.LevelRenderer.getLightColor(entity.level(),neighbour,at);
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
        renderPart(entity,entity.getBlockState(),BlockPos.ZERO,parts.root(),partialTick,pose,buffers,light);
        if(appearance.contains("state"))renderPart(entity,entity.partnerState(),entity.partnerOffset(),parts.partner(),partialTick,pose,buffers,light);
        super.render(entity,yaw,partialTick,pose,buffers,light);
    }
    private void renderPart(TransfiguredBlockEntity entity,BlockState state,BlockPos offset,CachedPart part,float partialTick,PoseStack pose,MultiBufferSource buffers,int light) {
        pose.pushPose();pose.translate(offset.getX()-.5,offset.getY(),offset.getZ()-.5);
        var blockEntity=part.blockEntity;
        if(state.getRenderShape()==RenderShape.MODEL) {
            var pos=entity.blockPosition().offset(offset);
            if(part.tick!=entity.level().getGameTime() || !pos.equals(part.pos)) {
                var dispatcher=context.getBlockRenderDispatcher();var model=dispatcher.getBlockModel(state);
                var modelClass=model.getClass();
                boolean staticModel=(part.blockEntity==null || part.blockEntity instanceof net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity) && (modelClass==net.minecraft.client.resources.model.SimpleBakedModel.class
                    || modelClass==net.minecraft.client.resources.model.WeightedBakedModel.class || modelClass==net.minecraft.client.resources.model.MultiPartBakedModel.class);
                boolean changed=!staticModel || environmentChanged(entity,state,pos,part);
                if(changed || !pos.equals(part.pos)) {
                    long seed=state.getSeed(pos);var random=RandomSource.create(seed);
                    var modelData=blockEntity==null?ModelData.EMPTY:blockEntity.getModelData();
                    var localPose=new PoseStack();int index=0;
                    for(var type:model.getRenderTypes(state,random,modelData)) {
                        var movingType=net.neoforged.neoforge.client.RenderTypeHelper.getMovingBlockRenderType(type);
                        movingType=BATCHES.getOrDefault(movingType,movingType);
                        if(index>=part.meshes.size())part.meshes.add(new Mesh(movingType));
                        if(part.meshes.get(index).type!=movingType)part.meshes.set(index,new Mesh(movingType));
                        var mesh=part.meshes.get(index++);mesh.size=0;
                        dispatcher.getModelRenderer().tesselateBlock(entity.level(),model,state,pos,localPose,mesh,false,
                            random,seed,OverlayTexture.NO_OVERLAY,modelData,type);
                    }
                    part.meshes.subList(index,part.meshes.size()).clear();
                }
                part.tick=entity.level().getGameTime();part.pos=pos;
            }
            for(var mesh:part.meshes)mesh.render(pose.last(),buffers.getBuffer(mesh.type));
            var modelOffset=state.getOffset(entity.level(),pos);
            pose.translate(modelOffset.x*part.meshes.size(),modelOffset.y*part.meshes.size(),modelOffset.z*part.meshes.size());
        }
        if(blockEntity!=null) {
            var renderer=net.minecraft.client.Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
            if(renderer!=null)renderer.render(blockEntity,partialTick,pose,buffers,light,OverlayTexture.NO_OVERLAY);
        }
        pose.popPose();
    }
    @Override public ResourceLocation getTextureLocation(TransfiguredBlockEntity entity) {return TextureAtlas.LOCATION_BLOCKS;}
}
