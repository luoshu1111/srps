package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import org.joml.Matrix4f;
import org.joml.Vector3f;

// 验证局部纸片跨棱边包裹、统一比例、裁剪和动画附着。
public final class ErosionCrackChecks {
    private record Point(float x,float y,float z,float u,float v,float nx,float ny,float nz) {}
    private static final class Capture implements VertexConsumer {
        final List<Point> points=new ArrayList<>();
        @Override public void addVertex(float x,float y,float z,int color,float u,float v,int overlay,int light,float nx,float ny,float nz) {
            points.add(new Point(x,y,z,u,v,nx,ny,nz));
        }
        @Override public VertexConsumer addVertex(float x,float y,float z) {throw new AssertionError("Expected complete vertices");}
        @Override public VertexConsumer setColor(int r,int g,int b,int a) {return this;}
        @Override public VertexConsumer setUv(float u,float v) {return this;}
        @Override public VertexConsumer setUv1(int u,int v) {return this;}
        @Override public VertexConsumer setUv2(int u,int v) {return this;}
        @Override public VertexConsumer setNormal(float x,float y,float z) {return this;}
    }
    private static ErosionCrackLayer.SurfaceVertices vertices(ModelPart model,PoseStack pose) {
        var vertices=new ErosionCrackLayer.SurfaceVertices();vertices.clear();model.render(pose,vertices,0,0,-1);return vertices;
    }
    private static List<Point> draw(ErosionCrackPatch[] patches,int stage,ErosionCrackLayer.SurfaceVertices vertices) {
        var capture=new Capture();for(int i=0;i<stage;i++)patches[i].draw(vertices,capture,0);return capture.points;
    }
    private static ModelPart box(float width,float height,float depth) {
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create().texOffs(13,17).addBox(0,0,0,width,height,depth),PartPose.ZERO);
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }
    private static Vector3f position(ErosionCrackPatch.Mesh mesh,ErosionCrackPatch.Fragment fragment,ErosionCrackPatch.Corner corner) {
        var result=new Vector3f();for(int i=0;i<4;i++)result.fma(corner.weights()[i],mesh.faces[fragment.face()][i]);return result;
    }
    private static float area(ErosionCrackPatch.Mesh mesh,ErosionCrackPatch patch) {
        float area=0;
        for(var fragment:patch.fragments) {
            var corners=fragment.corners();var a=position(mesh,fragment,corners.getFirst());
            for(int i=1;i<corners.size()-1;i++)area+=position(mesh,fragment,corners.get(i)).sub(a)
                .cross(position(mesh,fragment,corners.get(i+1)).sub(a)).length()*.5F;
        }
        return area;
    }
    private static void proportion(ErosionCrackPatch.Mesh mesh,ErosionCrackPatch patch,float side) {
        for(var fragment:patch.fragments)for(var a:fragment.corners()) {
            check(a.u()>=0 && a.u()<=1 && a.v()>=0 && a.v()<=1,"Paper is clipped at its boundary without texture clamping streaks");
            for(var b:fragment.corners()) {
                float texture=(float)Math.hypot(a.u()-b.u(),a.v()-b.v())*side;
                check(near(texture,position(mesh,fragment,a).distance(position(mesh,fragment,b))),"Every surface keeps the same physical texel scale without stretching");
            }
        }
    }
    public static void run() {
        var model=box(16,16,16);var pose=new PoseStack();var original=vertices(model,pose);
        var mesh=new ErosionCrackPatch.Mesh(original,new Matrix4f());
        var center=mesh.wrap(0,.5F,.5F,0,.4F);
        check(center.fragments.size()==1 && near(area(mesh,center),.16F),"A small central patch covers only its local area");
        var edge=mesh.wrap(0,.98F,.5F,0,.4F);
        check(edge.fragments.size()==2 && near(area(mesh,edge),.16F),"A single paper patch folds onto the neighboring face without changing area");
        int shared=0;
        for(var a:edge.fragments.get(0).corners())for(var b:edge.fragments.get(1).corners())
            if(position(mesh,edge.fragments.get(0),a).distance(position(mesh,edge.fragments.get(1),b))<.00001F) {
                check(near(a.u(),b.u()) && near(a.v(),b.v()),"Crack coordinates join continuously across the folded edge");shared++;
            }
        check(shared>=2,"Both ends of the fold share a continuous UV seam");
        var corner=mesh.wrap(0,.98F,.98F,0,.4F);
        check(corner.fragments.size()==3,"A local patch near a cube corner reaches three neighboring faces");
        check(area(mesh,corner)<=.16001F,"Corner folds never expand a local paper into whole faces");
        proportion(mesh,center,.4F);proportion(mesh,edge,.4F);proportion(mesh,corner,.4F);
        var narrow=new ErosionCrackPatch.Mesh(vertices(box(32,16,2),pose),new Matrix4f());
        var folded=narrow.wrap(0,.98F,.5F,.3F,.3F);proportion(narrow,folded,.3F);
        var separate=new MeshDefinition();
        separate.getRoot().addOrReplaceChild("first",CubeListBuilder.create().addBox(0,0,0,16,16,16),PartPose.ZERO);
        separate.getRoot().addOrReplaceChild("second",CubeListBuilder.create().addBox(0,0,0,16,16,16),PartPose.offset(32,0,0));
        var disconnected=new ErosionCrackPatch.Mesh(vertices(LayerDefinition.create(separate,64,64).bakeRoot(),pose),new Matrix4f());
        check(disconnected.wrap(0,.98F,.98F,0,.4F).fragments.stream().allMatch(fragment -> fragment.face()<6),
            "Local paper cannot project through air onto disconnected surfaces");
        for(long seed=0;seed<32;seed++) {
            var patches=mesh.scatter(seed);List<Point> previous=List.of();
            for(int stage=0;stage<=4;stage++) {
                var points=draw(patches,stage,original);
                check(stage==0 || points.size()>previous.size(),"Every stage adds one local patch, potentially spanning several faces");
                check(points.subList(0,previous.size()).equals(previous),"Earlier patches remain anchored when the stage rises");
                check(points.equals(draw(mesh.scatter(seed),stage,original)),"Fixed random seeds preserve placement");
                previous=points;
            }
        }
        var patches=new ErosionCrackPatch[]{corner};var first=draw(patches,1,original);
        check(!draw(mesh.scatter(1),4,original).equals(draw(mesh.scatter(2),4,original)),"Entities have different local placements");
        var animated=new PoseStack();animated.translate(3,4,5);animated.mulPose(Axis.YP.rotationDegrees(90));
        var moved=draw(patches,1,vertices(model,animated));
        for(int i=0;i<first.size();i++) {
            var a=first.get(i);var b=moved.get(i);
            check(near(b.x,a.z+3) && near(b.y,a.y+4) && near(b.z,5-a.x) && a.u==b.u && a.v==b.v,"Camera transforms never slide the attached patch");
        }
        model.getChild("body").xRot=.7F;
        var bent=draw(patches,1,vertices(model,pose));
        for(int i=0;i<first.size();i++) {
            var a=first.get(i);var b=bent.get(i);
            check(near(a.x,b.x) && near(b.y,(float)(a.y*Math.cos(.7)-a.z*Math.sin(.7)))
                && near(b.z,(float)(a.y*Math.sin(.7)+a.z*Math.cos(.7))) && a.u==b.u && a.v==b.v,"The cached paper follows part animation without reprojecting");
        }
        var empty=vertices(new ModelPart(List.of(),java.util.Map.of()),pose);
        check(draw(new ErosionCrackPatch.Mesh(empty,new Matrix4f()).scatter(1),4,empty).isEmpty(),"Empty geometry is safe");
        var flat=vertices(box(8,8,0),pose);
        check(!draw(new ErosionCrackPatch.Mesh(flat,new Matrix4f()).scatter(1),4,flat).isEmpty(),"Degenerate side faces do not prevent planar patches");
    }
    private static boolean near(float a,float b) {return Math.abs(a-b)<.00002F;}
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
}
