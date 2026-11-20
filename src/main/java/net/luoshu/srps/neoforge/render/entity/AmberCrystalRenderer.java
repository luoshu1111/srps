package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.luoshu.srps.neoforge.entity.misc.AmberCrystalEntity;
import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

public final class AmberCrystalRenderer extends EntityRenderer<AmberCrystalEntity> {
    private record Surface(Set<BlockPos> layout,Map<BlockPos,List<Direction>> faces) {}
    private final Map<AmberCrystalEntity,Surface> surfaces=new WeakHashMap<>();
    private final BlockRenderDispatcher blocks;
    public AmberCrystalRenderer(EntityRendererProvider.Context context) {
        super(context);
        blocks=context.getBlockRenderDispatcher();
    }
    @Override public ResourceLocation getTextureLocation(AmberCrystalEntity entity) {return TextureAtlas.LOCATION_BLOCKS;}

    @Override public void render(AmberCrystalEntity entity,float yaw,float partialTick,PoseStack pose,MultiBufferSource buffers,int light) {
        var layout=entity.offsets();
        var surface=surfaces.get(entity);
        if(surface==null || surface.layout()!=layout) {
            var faces=new LinkedHashMap<BlockPos,List<Direction>>();
            for(var cell:layout) {
                var visible=new ArrayList<Direction>();
                for(var side:Direction.values())if(!layout.contains(cell.relative(side)))visible.add(side);
                if(!visible.isEmpty())faces.put(cell,visible);
            }
            surface=new Surface(layout,faces);
            surfaces.put(entity,surface);
        }
        var state=SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState();
        var model=blocks.getBlockModel(state);
        var random=RandomSource.create();
        var vertices=buffers.getBuffer(Sheets.solidBlockSheet());
        for(var entry:surface.faces().entrySet()) {
            var cell=entry.getKey();
            var pos=entity.blockPosition().offset(cell);
            long seed=state.getSeed(pos);
            pose.pushPose();
            pose.translate(cell.getX()-.5,cell.getY(),cell.getZ()-.5);
            for(var side:entry.getValue()) {
                random.setSeed(seed);
                float shade=entity.level().getShade(side,true);
                int brightness=LevelRenderer.getLightColor(entity.level(),pos.relative(side));
                for(var quad:model.getQuads(state,side,random))
                    vertices.putBulkData(pose.last(),quad,shade,shade,shade,1,brightness,OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
        }
        super.render(entity,yaw,partialTick,pose,buffers,light);
    }
}
