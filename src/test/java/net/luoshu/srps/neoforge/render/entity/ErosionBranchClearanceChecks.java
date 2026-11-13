package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class ErosionBranchClearanceChecks {
    private static ErosionBranchClearance.Box box(float x,float y,float z,float hx,float hy,float hz) {
        return new ErosionBranchClearance.Box(new Vector3f(x,y,z),
            new Vector3f[]{new Vector3f(1,0,0),new Vector3f(0,1,0),new Vector3f(0,0,1)},new Vector3f(hx,hy,hz));
    }
    private static ErosionBranchClearance importedBranch() {
        var vertices=new ErosionCrackLayer.SurfaceVertices();vertices.clear();var positions=new ArrayList<Vector3f>();
        try(var stream=ErosionBranchClearanceChecks.class.getResourceAsStream("/assets/srps/models/entity/erosion_branch.obj");
            var reader=new BufferedReader(new InputStreamReader(java.util.Objects.requireNonNull(stream),StandardCharsets.UTF_8))) {
            for(String line;(line=reader.readLine())!=null;) {
                String[] parts=line.split("\\s+");
                if(parts[0].equals("v"))positions.add(new Vector3f(Float.parseFloat(parts[1]),Float.parseFloat(parts[2]),Float.parseFloat(parts[3])));
                if(parts[0].equals("f"))for(int i=1;i<=4;i++) {
                    var point=positions.get(Integer.parseInt(parts[i].split("/")[0])-1);vertices.addVertex(point.x,point.y,point.z);
                }
            }
        }catch(java.io.IOException exception) {throw new AssertionError(exception);}
        check(vertices.count==14*24,"Collision geometry includes every cube from the current imported branch");
        float minimum=Float.POSITIVE_INFINITY,maximum=Float.NEGATIVE_INFINITY;
        for(var point:positions) {minimum=Math.min(minimum,point.y);maximum=Math.max(maximum,point.y);}
        check(Math.abs(minimum)<1E-6F && Math.abs(maximum-1)<1E-6F,"The lowest branch vertex meets the skin without changing normalized height");
        return new ErosionBranchClearance(ErosionBranchClearance.boxes(vertices));
    }
    static void run() {
        var large=box(0,0,0,1,1,1);var inside=box(.3F,0,0,.1F,.1F,.1F);
        check(large.intersects(inside) && inside.intersects(large),"Fully contained geometry is detected even without crossing surface triangles");
        var bar=box(0,0,0,1,.05F,.05F);var crossing=bar.transform(new Matrix4f().rotateY((float)Math.PI/2));
        check(bar.intersects(crossing),"Crossing edges collide even if no box corner lies inside the other box");
        check(!bar.intersects(bar.transform(new Matrix4f().translate(0,.12F,0))),"Nearby separated geometry remains visible");
        var camera=new Matrix4f().translation(5,-3,7).rotateXYZ(.2F,.6F,-.4F).scale(1.7F);
        check(bar.transform(camera).intersects(crossing.transform(camera)),"Collision detection is invariant under camera and entity transforms");
        check(!bar.transform(camera).intersects(bar.transform(new Matrix4f(camera).translate(0,.12F,0))),"Rotated separation remains independent of the camera");

        check(large.intersectsTriangle(new Vector3f(-2,0,-2),new Vector3f(2,0,-2),new Vector3f(0,0,2)),
            "A crack crossing a body part is detected even when all triangle corners are outside");
        check(!large.intersectsTriangle(new Vector3f(-2,1.001F,-2),new Vector3f(2,1.001F,-2),new Vector3f(0,1.001F,2)),
            "A crack offset above its own skin is not falsely obstructed");

        var imported=importedBranch();growthChecks(imported);int visible=0,obstructed=0;
        for(boolean slim:new boolean[]{false,true})for(boolean outer:new boolean[]{false,true})for(int seed=0;seed<12;seed++) {
            var player=new PlayerModel<LivingEntity>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE,slim),64,64).bakeRoot(),slim);
            player.jacket.visible=player.leftSleeve.visible=player.rightSleeve.visible=player.leftPants.visible=player.rightPants.visible=outer;
            var surfaces=new ErosionCrackLayer.SurfaceVertices();var all=new ErosionCrackLayer.SurfaceVertices();var pose=new PoseStack();
            ErosionCrackLayer.capture(player,pose,surfaces,0);all.clear();player.renderToBuffer(pose,all,0,0,-1);
            var body=ErosionBranchClearance.boxes(all);var mesh=new ErosionCrackPatch.Mesh(surfaces,new Matrix4f());
            check(body.size()==(outer?12:7),"Body obstacles retain the head even though player crack placement excludes it");
            for(var patch:mesh.scatter(seed))if(!imported.clear(patch.branchPose(surfaces).last().pose(),body))obstructed++;
            var initialBody=body;
            var patches=mesh.scatter(seed,patch -> patch.clearBranchPose(surfaces,imported,initialBody)!=null);
            for(var patch:patches)check(patch.clearBranchPose(surfaces,imported,body)!=null,"Initial scattering finds four exposed attachment locations on both player models: slim="+slim+", outer="+outer+", seed="+seed);
            for(float angle:new float[]{0,.4F,.9F,1.4F,-.9F}) {
                player.leftArm.xRot=angle;player.rightArm.xRot=-angle;player.leftLeg.xRot=-angle*.6F;player.rightLeg.xRot=angle*.6F;
                player.head.yRot=angle;player.hat.copyFrom(player.head);player.leftSleeve.copyFrom(player.leftArm);player.rightSleeve.copyFrom(player.rightArm);
                player.leftPants.copyFrom(player.leftLeg);player.rightPants.copyFrom(player.rightLeg);
                ErosionCrackLayer.capture(player,pose,surfaces,0);all.clear();player.renderToBuffer(pose,all,0,0,-1);body=ErosionBranchClearance.boxes(all);
                for(var patch:patches) {
                    var safe=patch.clearBranchPose(surfaces,imported,body);
                    if(safe==null)continue;
                    visible++;check(imported.clear(safe.last().pose(),body),"No rendered branch intersects the animated body, arms, legs or head");
                    var original=patch.branchPose(surfaces).last().pose();
                    check(Math.abs(original.determinant()-safe.last().pose().determinant())<1E-6F,"Collision avoidance keeps the user-approved branch size");
                    var painted=new ErosionCrackLayer.SurfaceVertices();painted.clear();patch.draw(surfaces,painted,0);
                    check(painted.count>0,"Every visible branch also renders its paired crack");
                    for(int i=0;i<painted.count;i+=4) {
                        var a=point(painted,i);var b=point(painted,i+1);var c=point(painted,i+2);
                        for(var obstacle:body)check(!obstacle.intersectsTriangle(a,b,c),"Every rendered crack fragment also avoids the animated body");
                    }
                }
            }
        }
        check(obstructed>0 && visible>700,"Regression exercises formerly intersecting roots and retains most branches during movement");
        var cubes=new MeshDefinition();
        cubes.getRoot().addOrReplaceChild("body",CubeListBuilder.create().addBox(0,0,0,16,16,16),PartPose.ZERO);
        cubes.getRoot().addOrReplaceChild("limb",CubeListBuilder.create().addBox(0,0,0,16,16,16),PartPose.offset(16,0,0));
        var model=LayerDefinition.create(cubes,64,64).bakeRoot();var vertices=new ErosionCrackLayer.SurfaceVertices();vertices.clear();model.render(new PoseStack(),vertices,0,0,-1);
        var mesh=new ErosionCrackPatch.Mesh(vertices,new Matrix4f());int face=-1;
        for(int i=0;i<vertices.count/4;i++)if(vertices.data[i*24+3]>.9F && Math.abs(vertices.data[i*24]-1)<1E-6F)face=i;
        check(face>=0,"Find an inward-facing attachment beside another model part");
        check(mesh.wrap(face,.5F,.5F,0,.5F).clearBranchPose(vertices,imported,ErosionBranchClearance.boxes(vertices))==null,
            "A branch on a non-player model cannot emerge through the neighboring solid part");
        System.out.println("Branch clearance checks passed: imported geometry, paired crack clearance, limb motion and head obstacles.");
    }
    private static Vector3f point(ErosionCrackLayer.SurfaceVertices vertices,int index) {
        return new Vector3f(vertices.data[index*6],vertices.data[index*6+1],vertices.data[index*6+2]);
    }
    private static void growthChecks(ErosionBranchClearance imported) {
        var outward=new Matrix4f().translation(1,0,0).rotateZ(-(float)Math.PI/2);
        var inward=new Matrix4f().translation(1,0,0).rotateZ((float)Math.PI/2);
        check(ErosionBranchClearance.outward(outward,new Vector3f()) && !ErosionBranchClearance.outward(inward,new Vector3f()),
            "Growth rejects inward-facing surfaces even if an inner gap currently has room");
        int accepted=0;
        for(boolean slim:new boolean[]{false,true})for(int seed=0;seed<16;seed++) {
            var player=new PlayerModel<LivingEntity>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE,slim),64,64).bakeRoot(),slim);
            var surfaces=new ErosionCrackLayer.SurfaceVertices();var all=new ErosionCrackLayer.SurfaceVertices();var pose=new PoseStack();
            ErosionCrackLayer.capture(player,pose,surfaces,0);all.clear();player.renderToBuffer(pose,all,0,0,-1);
            var body=ErosionBranchClearance.boxes(all);var center=ErosionBranchClearance.bodyCenter(body);
            var camera=new Matrix4f().translation(4,-2,7).rotateXYZ(.3F,.7F,.2F).scale(1.3F);
            check(camera.transformPosition(new Vector3f(center)).distance(ErosionBranchClearance.bodyCenter(body.stream().map(box -> box.transform(camera)).toList()))<.00001F,
                "The outward preference does not change with camera orientation");
            var mesh=new ErosionCrackPatch.Mesh(surfaces,new Matrix4f());var patches=new ErosionCrackPatch[4];
            var occupied=new ArrayList<ErosionBranchClearance.Growth>();int[] counts=new int[4];
            for(int slot=0;slot<4;slot++) {
                var patch=mesh.scatter(seed,slot,candidate -> candidate.clearBranchPose(surfaces,imported,body,occupied,center)!=null);
                patches[slot]=patch;var born=patch.grownBranchPose(surfaces);
                if(born==null) {check(patch.fragments.isEmpty(),"An invalid birth candidate is discarded instead of cached as a fallback");continue;}
                check(ErosionBranchClearance.outward(born.last().pose(),center) && imported.clear(born.last().pose(),body),
                    "Every generated branch starts outside the body and points away from the body center");
                var growth=patch.reserve(imported,born);
                for(var previous:occupied) {
                    check(growth.center().distance(previous.center())+1E-6F>=(growth.radius()+previous.radius())*1.15F,
                        "Every new pair leaves a gap beyond both crack footprints");
                    check(imported.clear(born.last().pose(),previous.boxes()),"New branches do not intersect earlier branches");
                }
                occupied.add(growth);accepted++;
                var painted=new ErosionCrackLayer.SurfaceVertices();painted.clear();patch.draw(surfaces,painted,0);counts[slot]=painted.count;
                check(counts[slot]>0,"Only successful births render their paired crack");
            }
            var rejected=mesh.scatter(seed,0,candidate -> false);var nothing=new ErosionCrackLayer.SurfaceVertices();nothing.clear();rejected.draw(surfaces,nothing,0);
            check(rejected.grownBranchPose(surfaces)==null && nothing.count==0,"Exhausting all spawn attempts never renders the first rejected candidate");
            for(int frame=0;frame<20;frame++) {
                float angle=(float)Math.sin(frame*.3F);
                player.leftArm.xRot=angle;player.rightArm.xRot=-angle;player.leftLeg.xRot=-angle*.6F;player.rightLeg.xRot=angle*.6F;
                player.leftSleeve.copyFrom(player.leftArm);player.rightSleeve.copyFrom(player.rightArm);
                player.leftPants.copyFrom(player.leftLeg);player.rightPants.copyFrom(player.rightLeg);
                ErosionCrackLayer.capture(player,pose,surfaces,0);
                for(int slot=0;slot<4;slot++) {
                    var painted=new ErosionCrackLayer.SurfaceVertices();painted.clear();var tree=patches[slot].drawGrown(surfaces,painted,frame&7);
                    check((tree!=null)==(counts[slot]>0) && painted.count==counts[slot],
                        "Born pairs remain visible through animation; rejected births remain absent without blinking or rerolling");
                }
            }
        }
        check(accepted>=48,"Strict spacing and outward checks still allow useful growth on both player models");
        System.out.println("Growth checks passed: strict birth rejection, outward placement, separated pairs and persistent visibility.");
    }
    private static void check(boolean condition,String message) {if(!condition)throw new AssertionError(message);}
}
