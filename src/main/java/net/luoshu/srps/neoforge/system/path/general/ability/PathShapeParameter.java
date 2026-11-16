package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public record PathShapeParameter(Form form,Direction facing) {
    public enum Form { WALL,SHELL }
    public PathShapeParameter {java.util.Objects.requireNonNull(form);java.util.Objects.requireNonNull(facing);}
    public List<BlockPos> offsets(int count,int layer) {
        if(layer<0 || layer>10)throw net.luoshu.srps.neoforge.i18n.Texts.error("srps.amber.invalid_layer");
        if(layer==0)return offsets(count);
        if(count<1 || count>4096)throw net.luoshu.srps.neoforge.i18n.Texts.error("srps.parameter.invalid_shape_count");
        var result=new ArrayList<BlockPos>();
        if(form==Form.WALL) {
            int width=(int)Math.ceil(Math.sqrt(count)),height=(count+width-1)/width;
            boolean alongX=facing.getAxis()!=Direction.Axis.X;
            for(int y=-layer;y<height+layer;y++)for(int side=-width/2-layer;side<width-width/2+layer;side++)
                result.add(new BlockPos(alongX?side:0,y,alongX?0:side));
        } else {
            return shell(count,layer);
        }
        return List.copyOf(result);
    }
    public List<BlockPos> offsets(int count) {
        if(count<1 || count>4096)throw net.luoshu.srps.neoforge.i18n.Texts.error("srps.parameter.invalid_shape_count");
        var result=new ArrayList<BlockPos>();
        if(form==Form.WALL) {
            int width=(int)Math.ceil(Math.sqrt(count));
            boolean alongX=facing.getAxis()!=Direction.Axis.X;
            for(int i=0;i<count;i++) {int side=i%width-width/2;result.add(new BlockPos(alongX?side:0,i/width,alongX?0:side));}
        } else {
            return shell(count,0);
        }
        return List.copyOf(result);
    }
    private static List<BlockPos> shell(int count,int layer) {
        int radius=0;var offsets=sphere(radius);
        while(offsets.size()<count)offsets=sphere(++radius);
        return layer==0?List.copyOf(offsets.subList(0,count)):List.copyOf(sphere(radius+layer));
    }
    private static List<BlockPos> sphere(int radius) {
        var result=new ArrayList<BlockPos>();
        int inner=Math.max(0,2*radius-1),outer=2*radius+1;
        for(int y=-radius;y<=radius;y++)for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++) {
            int distance=4*(x*x+y*y+z*z);
            if(distance>=inner*inner && distance<outer*outer)result.add(new BlockPos(x,y,z));
        }
        return result;
    }
}
