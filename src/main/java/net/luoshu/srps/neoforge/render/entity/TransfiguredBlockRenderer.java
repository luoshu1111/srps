package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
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

// 在同一插值位置绘制组合模型及原版方块实体模型。
public final class TransfiguredBlockRenderer extends EntityRenderer<TransfiguredBlockEntity> {
    private final EntityRendererProvider.Context context;
    private final WeakHashMap<TransfiguredBlockEntity,CachedParts> cache=new WeakHashMap<>();
    private record CachedParts(CompoundTag appearance,BlockEntity root,BlockEntity partner) {}
    public TransfiguredBlockRenderer(EntityRendererProvider.Context context) {super(context);this.context=context;shadowRadius=.5F;}
    private BlockEntity blockEntity(TransfiguredBlockEntity entity,BlockState state,BlockPos offset,CompoundTag tag) {
        if(!(state.getBlock() instanceof EntityBlock block))return null;
        var result=block.newBlockEntity(entity.blockPosition().offset(offset),state);
        if(result!=null) {result.setLevel(entity.level());result.loadWithComponents(tag,entity.level().registryAccess());}
        return result;
    }
    @Override public void render(TransfiguredBlockEntity entity,float yaw,float partialTick,PoseStack pose,MultiBufferSource buffers,int light) {
        if(entity.follower())return;
        var appearance=entity.appearance();var parts=cache.get(entity);
        if(parts==null || parts.appearance()!=appearance) {
            parts=new CachedParts(appearance,blockEntity(entity,entity.getBlockState(),BlockPos.ZERO,appearance.getCompound("blockEntity")),
                appearance.contains("state")?blockEntity(entity,entity.partnerState(),entity.partnerOffset(),appearance.getCompound("partnerBlockEntity")):null);
            cache.put(entity,parts);
        }
        renderPart(entity,entity.getBlockState(),BlockPos.ZERO,parts.root(),partialTick,pose,buffers,light);
        if(appearance.contains("state"))renderPart(entity,entity.partnerState(),entity.partnerOffset(),parts.partner(),partialTick,pose,buffers,light);
        super.render(entity,yaw,partialTick,pose,buffers,light);
    }
    private void renderPart(TransfiguredBlockEntity entity,BlockState state,BlockPos offset,BlockEntity blockEntity,float partialTick,PoseStack pose,MultiBufferSource buffers,int light) {
        pose.pushPose();pose.translate(offset.getX()-.5,offset.getY(),offset.getZ()-.5);
        if(state.getRenderShape()==RenderShape.MODEL) {
            var dispatcher=context.getBlockRenderDispatcher();var model=dispatcher.getBlockModel(state);
            var pos=entity.blockPosition().offset(offset);long seed=state.getSeed(pos);
            var modelData=blockEntity==null?ModelData.EMPTY:blockEntity.getModelData();
            for(var type:model.getRenderTypes(state,RandomSource.create(seed),modelData))
                dispatcher.getModelRenderer().tesselateBlock(entity.level(),model,state,pos,pose,
                    buffers.getBuffer(net.neoforged.neoforge.client.RenderTypeHelper.getMovingBlockRenderType(type)),false,
                    RandomSource.create(seed),seed,OverlayTexture.NO_OVERLAY,modelData,type);
        }
        if(blockEntity!=null) {
            var renderer=net.minecraft.client.Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
            if(renderer!=null)renderer.render(blockEntity,partialTick,pose,buffers,light,OverlayTexture.NO_OVERLAY);
        }
        pose.popPose();
    }
    @Override public ResourceLocation getTextureLocation(TransfiguredBlockEntity entity) {return TextureAtlas.LOCATION_BLOCKS;}
}
