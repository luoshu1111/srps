package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

public record PathShapeParameter(Form form,Direction facing,Vec3 direction) {
    public enum Form implements net.minecraft.util.StringRepresentable {
        WALL("wall","srps.shape.wall"),SHELL("shell","srps.shape.shell"),
        COLUMN("column","srps.shape.column"),CRYSTAL("crystal","srps.shape.crystal"),TREE("tree","srps.shape.tree");
        public static final com.mojang.serialization.Codec<Form> CODEC=net.minecraft.util.StringRepresentable.fromEnum(Form::values);
        private final String id,label;
        Form(String id,String label) {this.id=id;this.label=label;}
        @Override public String getSerializedName() {return id;}
        public String label() {return label;}
    }
    public PathShapeParameter {java.util.Objects.requireNonNull(form);java.util.Objects.requireNonNull(facing);if(direction!=null)direction=unit(direction);}
    public PathShapeParameter(Form form,Direction facing) {this(form,facing,null);}
    public PathShapeParameter(Form form,Vec3 direction) {
        this(form,Direction.NORTH,java.util.Objects.requireNonNull(direction));
    }
    private static Vec3 unit(Vec3 vector) {
        double scale=Math.max(Math.abs(vector.x),Math.max(Math.abs(vector.y),Math.abs(vector.z)));
        return !Double.isFinite(scale) || scale<1.0E-12?new Vec3(0,0,1):vector.scale(1/scale);
    }
    public List<BlockPos> offsets(int count,int layer) {
        if(direction!=null && form!=Form.SHELL)return orient(new PathShapeParameter(form,Direction.NORTH).offsets(count,layer));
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
            return form==Form.SHELL?shell(count,layer):solid(count,layer);
        }
        return List.copyOf(result);
    }
    public List<BlockPos> offsets(int count) {
        if(direction!=null && form!=Form.SHELL)return orient(new PathShapeParameter(form,Direction.NORTH).offsets(count));
        if(count<1 || count>4096)throw net.luoshu.srps.neoforge.i18n.Texts.error("srps.parameter.invalid_shape_count");
        var result=new ArrayList<BlockPos>();
        if(form==Form.WALL) {
            int width=(int)Math.ceil(Math.sqrt(count));
            boolean alongX=facing.getAxis()!=Direction.Axis.X;
            for(int i=0;i<count;i++) {int side=i%width-width/2;result.add(new BlockPos(alongX?side:0,i/width,alongX?0:side));}
        } else {
            return form==Form.SHELL?shell(count,0):solid(count,0);
        }
        return List.copyOf(result);
    }
    private List<BlockPos> orient(List<BlockPos> positions) {
        int axis=Math.abs(direction.y)>=Math.abs(direction.x) && Math.abs(direction.y)>=Math.abs(direction.z)?1:Math.abs(direction.x)>Math.abs(direction.z)?0:2;
        double[] normal={direction.x,direction.y,direction.z};
        int first=axis==0?2:0,second=axis==1?2:1;
        var result=new ArrayList<BlockPos>(positions.size());
        for(var pos:positions) {
            int[] point=new int[3];
            if(form==Form.WALL) {
                point[first]=pos.getX();point[second]=pos.getY();
                point[axis]=(int)Math.round(-(normal[first]*point[first]+normal[second]*point[second])/normal[axis]);
            } else {
                point[axis]=pos.getY()*(normal[axis]<0?-1:1);
                point[first]=pos.getX()+(int)Math.round(point[axis]*normal[first]/normal[axis]);
                point[second]=pos.getZ()+(int)Math.round(point[axis]*normal[second]/normal[axis]);
            }
            result.add(new BlockPos(point[0],point[1],point[2]));
        }
        return List.copyOf(result);
    }
    private List<BlockPos> solid(int count,int layer) {
        int radius=0;var positions=solid(radius);
        while(positions.size()<count)positions=solid(++radius);
        return layer==0?List.copyOf(positions.subList(0,count)):solid(radius+layer);
    }
    private List<BlockPos> solid(int radius) {
        var result=new java.util.LinkedHashSet<BlockPos>();
        int height=4*radius;
        for(int y=0;y<=height;y++)result.add(new BlockPos(0,y,0));
        if(form==Form.TREE) {
            for(int base=radius;base<=2*radius && radius>0;base+=radius)
                for(var direction:Direction.Plane.HORIZONTAL)for(int step=1;step<=radius;step++) {
                    var branch=BlockPos.ZERO.relative(direction,step).above(base+(step-1)/2);
                    result.add(branch);result.add(branch.above(step%2==0?1:0));
                }
        }
        for(int ring=1;ring<=(form==Form.COLUMN?2*radius:radius);ring++)for(int y=0;y<=height;y++) {
            int width=switch(form) {
                case COLUMN -> radius;
                case CRYSTAL -> Math.min(radius,Math.min(y,height-y));
                case TREE -> y<2*radius?0:Math.min(radius,height-y);
                default -> 0;
            };
            for(int x=-ring;x<=ring;x++)for(int z=-ring;z<=ring;z++) {
                if(Math.abs(x)+Math.abs(z)!=ring)continue;
                if(form==Form.COLUMN?x*x+z*z<=width*width:ring<=width)result.add(new BlockPos(x,y,z));
            }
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
