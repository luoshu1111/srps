package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public record PathShapeParameter(Form form,Direction facing) {
    public enum Form { WALL,SHELL }
    public PathShapeParameter {java.util.Objects.requireNonNull(form);java.util.Objects.requireNonNull(facing);}
    public List<BlockPos> offsets(int count) {
        if(count<1 || count>4096)throw net.luoshu.srps.neoforge.i18n.Texts.error("srps.parameter.invalid_shape_count");
        var result=new ArrayList<BlockPos>();
        if(form==Form.WALL) {
            int width=(int)Math.ceil(Math.sqrt(count));
            boolean alongX=facing.getAxis()!=Direction.Axis.X;
            for(int i=0;i<count;i++) {int side=i%width-width/2;result.add(new BlockPos(alongX?side:0,i/width,alongX?0:side));}
        } else {
            int radius=0;
            while((radius==0?1:24*radius*radius+2)<count)radius++;
            for(int y=-radius;y<=radius;y++)for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++)
                if(result.size()<count && Math.max(Math.abs(y),Math.max(Math.abs(x),Math.abs(z)))==radius)result.add(new BlockPos(x,y,z));
        }
        return List.copyOf(result);
    }
}
