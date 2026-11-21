package net.luoshu.srps.neoforge.client;

import com.lowdragmc.photon.client.gameobject.EmptyFXObject;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.*;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class BoxLandingGrid extends EmptyFXObject {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("srps:box_scan");
    private static final int GREEN_HOLD=5, FADE_TICKS=7;
    private static final AABB CUBE=new AABB(0,0,0,1,1,1);
    private static final List<AABB> FULL=List.of(CUBE);
    private static final Direction.Axis[] AXES=Direction.Axis.values();
    private record Face(BlockPos cell,Direction side,double plane,AABB uv) {}
    private final List<Face> faces=new ArrayList<>();
    private final AABB bounds;
    private final TextureAtlasSprite sprite;
    private float elapsed;
    private final int flightTicks;
    private float hitTime=-1;
    private final Set<BlockPos> cells;
    private static final Map<BoxLandingGrid,Integer> active=new WeakHashMap<>();

    private BoxLandingGrid(Level level,int flightTicks,Set<BlockPos> cells) {
        this.flightTicks=flightTicks;
        this.cells=cells;
        var shapes=new HashMap<BlockPos,List<AABB>>();
        var area=new AABB(cells.iterator().next());
        for(var source:cells) {
            var shape=level.getBlockState(source).getShape(level,source);
            shapes.put(source,shape.isEmpty() || shape==Shapes.block()?FULL:shape.toAabbs());
            area=area.minmax(new AABB(source));
        }
        bounds=area.inflate(.01);
        sprite=((TextureAtlas)Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES)).getSprite(TEXTURE);
        shapes.forEach((source,parts) -> {
            for(var side:Direction.values()) {
                var neighbor=shapes.get(source.relative(side));
                if(parts==FULL && neighbor==FULL)continue;
                for(var box:parts)addFace(source,side,box,parts,neighbor);
            }
        });
    }

    public static void show(Level level,int projectileId,int flightTicks,List<BlockPos> positions) {
        var cells=Set.copyOf(positions);
        for(var entry:active.entrySet()) {
            var grid=entry.getKey();
            if(entry.getValue()!=projectileId || grid.getLevel()!=level || !grid.isAlive() || grid.hitTime>=0)continue;
            if(flightTicks==0 && grid.cells.equals(cells)) {
                grid.hitTime=grid.elapsed;
                return;
            }
            grid.remove();
        }
        if(cells.isEmpty())return;
        var grid=new BoxLandingGrid(level,flightTicks,cells);
        if(flightTicks==0)grid.hitTime=0;
        grid.emit(() -> level);
        active.put(grid,projectileId);
    }

    public static Vec3 firstPersonScanCamera(net.minecraft.world.entity.Entity owner) {
        var mc=Minecraft.getInstance();
        if(owner!=mc.player || !mc.options.getCameraType().isFirstPerson())return null;
        for(var grid:active.keySet())
            if(grid.isAlive() && grid.getLevel()==mc.level)return mc.gameRenderer.getMainCamera().getPosition();
        return null;
    }

    private static VoxelShape rectangle(AABB box,Direction.Axis u,Direction.Axis v) {
        return Shapes.box(box.min(u),box.min(v),0,box.max(u),box.max(v),1);
    }

    private void addFace(BlockPos cell,Direction side,AABB box,List<AABB> parts,List<AABB> neighbor) {
        var axis=side.getAxis();
        int a=axis.ordinal(), sign=side.getAxisDirection().getStep();
        var u=AXES[(a+1)%3];
        var v=AXES[(a+2)%3];
        double plane=sign>0?box.max(axis):box.min(axis);
        var visible=rectangle(box,u,v);
        for(var other:parts) {
            if(other!=box && covers(other,axis,plane,sign))
                visible=Shapes.joinUnoptimized(visible,rectangle(other,u,v),BooleanOp.ONLY_FIRST);
        }
        if(neighbor!=null)for(var other:neighbor) {
            if(covers(other,axis,plane-sign,sign))
                visible=Shapes.joinUnoptimized(visible,rectangle(other,u,v),BooleanOp.ONLY_FIRST);
        }
        for(var rect:visible.toAabbs())faces.add(new Face(cell,side,plane,rect));
    }

    private static boolean covers(AABB other,Direction.Axis axis,double plane,int sign) {
        return sign>0?other.min(axis)<=plane && other.max(axis)>plane:other.min(axis)<plane && other.max(axis)>=plane;
    }

    @Override public boolean isAlive() {return !removed;}
    @Override public void updateTick(float dt) {
        elapsed+=dt;
        var mc=Minecraft.getInstance();
        if((hitTime>=0 && elapsed-hitTime>=GREEN_HOLD+FADE_TICKS) || mc.level!=getLevel() || mc.player==null || !mc.player.isAlive() || mc.player.isSpectator())remove();
    }
    @Override public AABB getRenderBoundingBox(float partialTick) {return bounds;}
    @Override public ParticleRenderType getRenderType() {return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;}

    @Override public void render(VertexConsumer buffer,Camera camera,float partialTick) {
        float time=elapsed+partialTick;
        float progress=Mth.clamp((time-1)/Math.max(1,flightTicks-1),0,1);
        float fade=hitTime<0?1:Mth.clamp((GREEN_HOLD+FADE_TICKS-(time-hitTime))/FADE_TICKS,0,1);
        var eye=camera.getPosition();
        for(var face:faces) {
            var side=face.side();
            var axis=side.getAxis();
            boolean positive=side.getAxisDirection()==Direction.AxisDirection.POSITIVE;
            double plane=face.cell().get(axis)+face.plane();
            if((eye.get(axis)>plane)!=positive)continue;
            var uv=face.uv();
            vertex(buffer,eye,face,uv.minX,uv.minY,progress,fade);
            vertex(buffer,eye,face,positive?uv.maxX:uv.minX,positive?uv.minY:uv.maxY,progress,fade);
            vertex(buffer,eye,face,uv.maxX,uv.maxY,progress,fade);
            vertex(buffer,eye,face,positive?uv.minX:uv.maxX,positive?uv.maxY:uv.minY,progress,fade);
        }
    }

    private void vertex(VertexConsumer out,Vec3 eye,Face face,double u,double v,float progress,float fade) {
        var side=face.side();
        var axis=side.getAxis();
        double p=face.plane()+side.getAxisDirection().getStep()*.004;
        double x=face.cell().getX()+(axis==Direction.Axis.X?p:axis==Direction.Axis.Y?v:u);
        double y=face.cell().getY()+(axis==Direction.Axis.X?u:axis==Direction.Axis.Y?p:v);
        double z=face.cell().getZ()+(axis==Direction.Axis.X?v:axis==Direction.Axis.Y?u:p);
        double span=bounds.getXsize()*.45+bounds.getYsize()+bounds.getZsize()*.25;
        float phase=(float)(((x-bounds.minX)*.45+y-bounds.minY+(z-bounds.minZ)*.25)/span);
        float sweep=Mth.clamp((progress-.30f*phase)/.78f,0,1);
        float green=hitTime>=0?1:.84f*sweep*sweep*(3-2*sweep);
        float front=hitTime>=0?1:1-Mth.clamp(Math.abs(progress-.30f*phase-.26f)/.22f,0,1);
        out.addVertex((float)(x-eye.x),(float)(y-eye.y),(float)(z-eye.z))
            .setUv(sprite.getU((float)u*.5f),sprite.getV((float)v*.5f))
            .setColor(1-.87f*green,1f,1-.55f*green,fade*(.80f+.20f*front))
            .setLight(LightTexture.FULL_BRIGHT);
    }
}
