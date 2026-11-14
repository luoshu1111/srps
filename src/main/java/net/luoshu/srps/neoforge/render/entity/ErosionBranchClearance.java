package net.luoshu.srps.neoforge.render.entity;

import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class ErosionBranchClearance {
    private static final ResourceLocation STATIC_TEXTURE=ResourceLocation.parse("srps:entities/erosion_branch_static");
    record Growth(Vector3f center,float radius,List<Box> boxes) {}
    record Box(Vector3f center,Vector3f[] axes,Vector3f half) {
        Box transform(Matrix4f matrix) {
            var directions=new Vector3f[3];var extents=new Vector3f(half);
            for(int i=0;i<3;i++) {
                directions[i]=matrix.transformDirection(new Vector3f(axes[i]));
                extents.setComponent(i,extents.get(i)*directions[i].length());directions[i].normalize();
            }
            return new Box(matrix.transformPosition(new Vector3f(center)),directions,extents);
        }
        boolean intersects(Box other) {
            float dx=other.center.x-center.x,dy=other.center.y-center.y,dz=other.center.z-center.z;
            float radius=half.length()+other.half.length();
            if(dx*dx+dy*dy+dz*dz>radius*radius)return false;
            var delta=new Vector3f(dx,dy,dz);
            for(var axis:axes)if(separated(other,delta,axis))return false;
            for(var axis:other.axes)if(separated(other,delta,axis))return false;
            var cross=new Vector3f();
            for(var a:axes)for(var b:other.axes) {
                a.cross(b,cross);
                if(cross.lengthSquared()>1E-10F && separated(other,delta,cross))return false;
            }
            return true;
        }
        private boolean separated(Box other,Vector3f delta,Vector3f axis) {
            float reach=0;
            for(int i=0;i<3;i++)reach+=half.get(i)*Math.abs(axes[i].dot(axis))+other.half.get(i)*Math.abs(other.axes[i].dot(axis));
            return Math.abs(delta.dot(axis))>=reach-1E-6F*axis.length();
        }
        boolean intersectsTriangle(Vector3f first,Vector3f second,Vector3f third) {
            var a=new Vector3f(first).sub(center);var b=new Vector3f(second).sub(center);var c=new Vector3f(third).sub(center);
            Vector3f[] edges={new Vector3f(b).sub(a),new Vector3f(c).sub(b),new Vector3f(a).sub(c)};
            var normal=new Vector3f(edges[0]).cross(edges[1]);
            if(normal.lengthSquared()<1E-16F || triangleSeparated(a,b,c,normal))return false;
            for(var axis:axes)if(triangleSeparated(a,b,c,axis))return false;
            var cross=new Vector3f();
            for(var edge:edges)for(var axis:axes) {
                edge.cross(axis,cross);
                if(cross.lengthSquared()>1E-12F && triangleSeparated(a,b,c,cross))return false;
            }
            return true;
        }
        private boolean triangleSeparated(Vector3f a,Vector3f b,Vector3f c,Vector3f axis) {
            float radius=0;
            for(int i=0;i<3;i++)radius+=half.get(i)*Math.abs(axes[i].dot(axis));
            float first=a.dot(axis),second=b.dot(axis),third=c.dot(axis),epsilon=1E-6F*axis.length();
            return Math.min(first,Math.min(second,third))>=radius-epsilon || Math.max(first,Math.max(second,third))<=-radius+epsilon;
        }
    }
    private final List<Box> branches;
    final List<Box> outlines;

    ErosionBranchClearance(List<Box> branches) {this.branches=List.copyOf(branches);outlines=List.of();}
    ErosionBranchClearance(BakedModel model) {
        var vertices=new ErosionCrackLayer.SurfaceVertices();vertices.clear();
        for(var quad:model.getQuads(null,null,RandomSource.create(42))) {
            if(!quad.getSprite().contents().name().equals(STATIC_TEXTURE))continue;
            int[] data=quad.getVertices();int stride=data.length/4;
            float leafEnd=quad.getSprite().getU(34F/64)+1E-6F;boolean leaf=true;
            for(int i=0;i<4;i++)leaf&=Float.intBitsToFloat(data[i*stride+4])<=leafEnd;
            if(!leaf)continue;
            for(int i=0;i<4;i++)vertices.addVertex(Float.intBitsToFloat(data[i*stride]),
                Float.intBitsToFloat(data[i*stride+1]),Float.intBitsToFloat(data[i*stride+2]));
        }
        var result=new ArrayList<>(boxes(vertices));
        try(var reader=Minecraft.getInstance().getResourceManager().getResourceOrThrow(
            ResourceLocation.parse("srps:models/entity/erosion_branch.json")).openAsReader()) {
            var bounds=branchBounds(reader);result.addAll(bounds.values());
            outlines=bounds.entrySet().stream().filter(entry -> entry.getKey().startsWith("negative_outline_")).map(Map.Entry::getValue).toList();
        }catch(java.io.IOException exception) {throw new IllegalStateException("srps.erosion_branch_clearance.text_1",exception);}
        branches=List.copyOf(result);
    }
    static Map<String,Box> branchBounds(Reader reader) {
        var result=new LinkedHashMap<String,Box>();
        var bounds=JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("branch_bounds");
        for(var entry:bounds) {
            var bound=entry.getAsJsonObject();var center=bound.getAsJsonArray("center");var half=bound.getAsJsonArray("half");
            var axes=bound.getAsJsonArray("axes");var directions=new Vector3f[3];
            for(int i=0;i<3;i++) {var axis=axes.get(i).getAsJsonArray();directions[i]=new Vector3f(axis.get(0).getAsFloat(),axis.get(1).getAsFloat(),axis.get(2).getAsFloat());}
            result.put(bound.get("name").getAsString(),new Box(
                new Vector3f(center.get(0).getAsFloat(),center.get(1).getAsFloat(),center.get(2).getAsFloat()),directions,
                new Vector3f(half.get(0).getAsFloat(),half.get(1).getAsFloat(),half.get(2).getAsFloat())));
        }
        return result;
    }
    boolean clear(Matrix4f matrix,List<Box> body) {
        if(branches.isEmpty())return false;
        for(var branch:branches) {
            var placed=branch.transform(matrix);
            for(var obstacle:body)if(placed.intersects(obstacle))return false;
        }
        return true;
    }
    Growth growth(Matrix4f matrix,float radius) {
        return new Growth(matrix.getTranslation(new Vector3f()),radius,branches.stream().map(box -> box.transform(matrix)).toList());
    }
    static Vector3f bodyCenter(List<Box> body) {
        var center=new Vector3f();float total=0;
        for(var box:body) {
            float volume=box.half().x*box.half().y*box.half().z;
            center.fma(volume,box.center());total+=volume;
        }
        return total>0?center.div(total):center;
    }
    static boolean outward(Matrix4f matrix,Vector3f center) {
        var direction=matrix.transformDirection(new Vector3f(0,1,0)).normalize();
        var radial=matrix.getTranslation(new Vector3f()).sub(center);
        return radial.lengthSquared()>1E-10F && direction.dot(radial)>=radial.length()*.05F;
    }
    static List<Box> boxes(ErosionCrackLayer.SurfaceVertices vertices) {
        var result=new ArrayList<Box>();
        for(int start=0;start<vertices.count;start+=24) {
            int end=Math.min(start+24,vertices.count);var x=new Vector3f(1,0,0);var y=new Vector3f(0,1,0);
            for(int face=start;face+3<end;face+=4) {
                var a=point(vertices,face+1).sub(point(vertices,face));
                var b=point(vertices,face+3).sub(point(vertices,face));
                if(a.lengthSquared()<1E-10F || b.lengthSquared()<1E-10F)continue;
                a.normalize();b.fma(-b.dot(a),a);
                if(b.lengthSquared()<1E-10F)continue;
                x=a;y=b.normalize();break;
            }
            Vector3f[] axes={x,y,new Vector3f(x).cross(y).normalize()};
            var minimum=new Vector3f(Float.POSITIVE_INFINITY);var maximum=new Vector3f(Float.NEGATIVE_INFINITY);
            var origin=point(vertices,start);
            for(int i=start;i<end;i++) {
                var relative=point(vertices,i).sub(origin);
                var projected=new Vector3f(relative.dot(axes[0]),relative.dot(axes[1]),relative.dot(axes[2]));
                minimum.min(projected);maximum.max(projected);
            }
            var center=new Vector3f(minimum).add(maximum).mul(.5F);
            var worldCenter=new Vector3f(origin);
            for(int i=0;i<3;i++)worldCenter.fma(center.get(i),axes[i]);
            result.add(new Box(worldCenter,axes,new Vector3f(maximum).sub(minimum).mul(.5F)));
        }
        return result;
    }
    private static Vector3f point(ErosionCrackLayer.SurfaceVertices vertices,int index) {
        return new Vector3f(vertices.data[index*6],vertices.data[index*6+1],vertices.data[index*6+2]);
    }
}
