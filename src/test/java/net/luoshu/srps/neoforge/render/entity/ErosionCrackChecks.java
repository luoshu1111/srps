package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class ErosionCrackChecks {
    private record Point(float x,float y,float z,float u,float v,float nx,float ny,float nz) {}
    private static final class Capture implements VertexConsumer {
        final List<Point> points=new ArrayList<>();
        @Override public void addVertex(float x,float y,float z,int color,float u,float v,int overlay,int light,float nx,float ny,float nz) {
            check(light==net.minecraft.client.renderer.LightTexture.FULL_BRIGHT && color==-1,"emissive_cracks_retain_their_palette_in_darkness");
            points.add(new Point(x,y,z,u,v,nx,ny,nz));
        }
        @Override public VertexConsumer addVertex(float x,float y,float z) {throw new AssertionError("expected_complete_vertices");}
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
            check(a.u()>=0 && a.u()<=1 && a.v()>=0 && a.v()<=1,"paper_is_clipped_at_its_boundary_without_texture_clamping_streaks");
            for(var b:fragment.corners()) {
                float texture=(float)Math.hypot(a.u()-b.u(),a.v()-b.v())*side;
                check(near(texture,position(mesh,fragment,a).distance(position(mesh,fragment,b))),"every_surface_keeps_the_same_physical_texel_scale_without_stretching");
            }
        }
    }
    private static void crossBlockChecks() {
        for(float gap:new float[]{0,.05F,.5F}) {
            var definition=new MeshDefinition();
            definition.getRoot().addOrReplaceChild("first",CubeListBuilder.create().addBox(0,0,0,16,16,16),PartPose.ZERO);
            definition.getRoot().addOrReplaceChild("second",CubeListBuilder.create().addBox(0,0,0,8,12,16),PartPose.offset(16+gap*16,4,0));
            var model=LayerDefinition.create(definition,64,64).bakeRoot();var pose=new PoseStack();var original=vertices(model,pose);
            var mesh=new ErosionCrackPatch.Mesh(original,new Matrix4f());int root=-1;
            for(int face=0;face<mesh.faces.length;face++) {
                boolean front=true;
                for(var point:mesh.faces[face])front&=near(point.z,0) && point.x<=1;
                if(front)root=face;
            }
            check(root>=0,"find_the_front_surface_of_the_first_block");
            var points=mesh.faces[root];var delta=new Vector3f(.98F,.6F,0).sub(points[0]);
            var x=new Vector3f(points[1]).sub(points[0]);var y=new Vector3f(points[3]).sub(points[0]);
            var patch=mesh.wrap(root,delta.dot(x)/x.lengthSquared(),delta.dot(y)/y.lengthSquared(),0,.7F);
            var across=patch.fragments.stream().filter(fragment -> {
                float average=0;for(var point:mesh.faces[fragment.face()])average+=point.x;
                return average/4>1+gap;
            }).toList();
            check(across.isEmpty()==(gap==.5F),"cracks_cross_partial_edges_and_small_seams_but_do_not_jump_to_distant_blocks");
            proportion(mesh,patch,.7F);
            if(across.isEmpty())continue;
            var front=patch.fragments.stream().filter(fragment -> {
                for(var point:mesh.faces[fragment.face()])if(!near(point.z,0))return false;
                return true;
            }).toList();
            check(front.size()==2,"one_crack_reaches_both_blocks_front_surfaces");
            for(var a:front.get(0).corners())for(var b:front.get(1).corners()) {
                float texture=(float)Math.hypot(a.u()-b.u(),a.v()-b.v())*.7F;
                check(near(texture,position(mesh,front.get(0),a).distance(position(mesh,front.get(1),b))),
                    "cross_block_texture_coordinates_preserve_scale_and_the_space_occupied_by_the_seam");
            }
            var target=new ErosionCrackPatch(across);var before=draw(new ErosionCrackPatch[]{target},1,original);
            model.getChild("second").zRot=.4F;
            var after=draw(new ErosionCrackPatch[]{target},1,vertices(model,pose));
            for(int i=0;i<before.size();i++) {
                var a=before.get(i);var b=after.get(i);float px=a.x-1-gap,py=a.y-.25F;
                check(near(b.x,1+gap+(float)(px*Math.cos(.4)-py*Math.sin(.4)))
                    && near(b.y,.25F+(float)(px*Math.sin(.4)+py*Math.cos(.4))) && a.u==b.u && a.v==b.v,
                    "each_crossed_fragment_stays_attached_to_its_own_independently_animated_block");
            }
        }
    }
    public static void run() {
        ErosionBranchMeshChecks.run();
        crossBlockChecks();
        branchChecks();
        pairedChecks();
        ErosionBranchClearanceChecks.run();
        var model=box(16,16,16);var pose=new PoseStack();var original=vertices(model,pose);
        var mesh=new ErosionCrackPatch.Mesh(original,new Matrix4f());
        var center=mesh.wrap(0,.5F,.5F,0,.4F);
        for(int slot=0;slot<4;slot++) {
            var search=mesh.new Search(123,slot);
            int[] attempts={0};
            for(int i=0;i<11;i++)check(search.advance(patch -> ++attempts[0]>=12)==null,"one_growth_step_checks_only_one_candidate");
            var incremental=search.advance(patch -> ++attempts[0]>=12);int[] synchronousAttempts={0};
            var synchronous=mesh.scatter(123,slot,patch -> ++synchronousAttempts[0]>=12);
            check(draw(new ErosionCrackPatch[]{incremental},1,original).equals(draw(new ErosionCrackPatch[]{synchronous},1,original)),
                "spreading_growth_across_frames_preserves_seeded_placement_and_geometry");
            var blocked=mesh.new Search(456,slot);
            for(int i=0;i<47;i++)check(blocked.advance(patch -> false)==null,"rejected_placements_remain_pending_until_exhausted");
            var emptyPatch=blocked.advance(patch -> false);
            check(emptyPatch.fragments.isEmpty() && blocked.advance(patch -> {throw new AssertionError("exhausted_searches_must_stay_cached");})==emptyPatch,
                "fully_blocked_growth_terminates_without_an_intersecting_fallback_or_repeated_searches");
        }
        randomSizeChecks(mesh,original);
        check(center.fragments.size()==1 && near(area(mesh,center),.16F),"a_small_central_patch_covers_only_its_local_area");
        var edge=mesh.wrap(0,.98F,.5F,0,.4F);
        check(edge.fragments.size()==2 && near(area(mesh,edge),.16F),"a_single_paper_patch_folds_onto_the_neighboring_face_without_changing_area");
        int shared=0;
        for(var a:edge.fragments.get(0).corners())for(var b:edge.fragments.get(1).corners())
            if(position(mesh,edge.fragments.get(0),a).distance(position(mesh,edge.fragments.get(1),b))<.00001F) {
                check(near(a.u(),b.u()) && near(a.v(),b.v()),"crack_coordinates_join_continuously_across_the_folded_edge");shared++;
            }
        check(shared>=2,"both_ends_of_the_fold_share_a_continuous_uv_seam");
        var corner=mesh.wrap(0,.98F,.98F,0,.4F);
        check(corner.fragments.size()==3,"a_local_patch_near_a_cube_corner_reaches_three_neighboring_faces");
        check(area(mesh,corner)<=.16001F,"corner_folds_never_expand_a_local_paper_into_whole_faces");
        proportion(mesh,center,.4F);proportion(mesh,edge,.4F);proportion(mesh,corner,.4F);
        var narrow=new ErosionCrackPatch.Mesh(vertices(box(32,16,2),pose),new Matrix4f());
        var folded=narrow.wrap(0,.98F,.5F,.3F,.3F);proportion(narrow,folded,.3F);
        var separate=new MeshDefinition();
        separate.getRoot().addOrReplaceChild("first",CubeListBuilder.create().addBox(0,0,0,16,16,16),PartPose.ZERO);
        separate.getRoot().addOrReplaceChild("second",CubeListBuilder.create().addBox(0,0,0,16,16,16),PartPose.offset(32,0,0));
        var disconnected=new ErosionCrackPatch.Mesh(vertices(LayerDefinition.create(separate,64,64).bakeRoot(),pose),new Matrix4f());
        check(disconnected.wrap(0,.98F,.98F,0,.4F).fragments.stream().allMatch(fragment -> fragment.face()<6),
            "local_paper_cannot_project_through_air_onto_disconnected_surfaces");
        for(long seed=0;seed<32;seed++) {
            var patches=mesh.scatter(seed);List<Point> previous=List.of();
            for(int stage=0;stage<=4;stage++) {
                var points=draw(patches,stage,original);
                check(stage==0 || points.size()>previous.size(),"every_stage_adds_one_local_patch_potentially_spanning_several_faces");
                check(points.subList(0,previous.size()).equals(previous),"earlier_patches_remain_anchored_when_the_stage_rises");
                check(points.equals(draw(mesh.scatter(seed),stage,original)),"fixed_random_seeds_preserve_placement");
                previous=points;
            }
        }
        var patches=new ErosionCrackPatch[]{corner};var first=draw(patches,1,original);
        for(int frame=0;frame<8;frame++) {
            var capture=new Capture();corner.draw(original,capture,frame);
            check(capture.points.size()==first.size(),"animation_preserves_the_wrapped_geometry");
            for(int i=0;i<first.size();i++) {
                var a=first.get(i);var b=capture.points.get(i);
                check(b.v>frame/8F && b.v<(frame+1)/8F && b.u>0 && b.u<1,"sampling_stays_inside_the_selected_frame");
                check(near(b.v-a.v,frame/8F) && a.u==b.u && a.x==b.x && a.y==b.y && a.z==b.z,
                    "eight_frame_animation_changes_only_the_sheet_offset");
            }
        }
        check(!draw(mesh.scatter(1),4,original).equals(draw(mesh.scatter(2),4,original)),"entities_have_different_local_placements");
        var animated=new PoseStack();animated.translate(3,4,5);animated.mulPose(Axis.YP.rotationDegrees(90));
        var moved=draw(patches,1,vertices(model,animated));
        for(int i=0;i<first.size();i++) {
            var a=first.get(i);var b=moved.get(i);
            check(near(b.x,a.z+3) && near(b.y,a.y+4) && near(b.z,5-a.x) && a.u==b.u && a.v==b.v,"camera_transforms_never_slide_the_attached_patch");
        }
        model.getChild("body").xRot=.7F;
        var bent=draw(patches,1,vertices(model,pose));
        for(int i=0;i<first.size();i++) {
            var a=first.get(i);var b=bent.get(i);
            check(near(a.x,b.x) && near(b.y,(float)(a.y*Math.cos(.7)-a.z*Math.sin(.7)))
                && near(b.z,(float)(a.y*Math.sin(.7)+a.z*Math.cos(.7))) && a.u==b.u && a.v==b.v,"the_cached_paper_follows_part_animation_without_reprojecting");
        }
        var empty=vertices(new ModelPart(List.of(),java.util.Map.of()),pose);
        check(draw(new ErosionCrackPatch.Mesh(empty,new Matrix4f()).scatter(1),4,empty).isEmpty(),"empty_geometry_is_safe");
        var flat=vertices(box(8,8,0),pose);
        check(!draw(new ErosionCrackPatch.Mesh(flat,new Matrix4f()).scatter(1),4,flat).isEmpty(),"degenerate_side_faces_do_not_prevent_planar_patches");
    }
    private static void branchChecks() {
        var model=box(16,16,16);var original=vertices(model,new PoseStack());
        var mesh=new ErosionCrackPatch.Mesh(original,new Matrix4f());
        for(int face=0;face<6;face++) {
            var patch=mesh.wrap(face,.4F,.6F,.7F,.5F);
            var matrix=patch.branchPose(original).last().pose();var points=mesh.faces[face];
            var normal=new Vector3f(original.data[face*24+3],original.data[face*24+4],original.data[face*24+5]);
            var center=new Vector3f(points[0]).lerp(points[1],.4F).fma(.6F,new Vector3f(points[3]).sub(points[0])).fma(.0015F,normal);
            check(matrix.transformPosition(new Vector3f()).distance(center)<.00002F,"branch_base_sits_at_the_crack_center_on_every_face");
            check(matrix.transformDirection(new Vector3f(0,1,0)).normalize().distance(normal)<.00002F,"branches_grow_outward_from_the_skin");
            check(near(matrix.transformDirection(new Vector3f(0,1,0)).length(),.375F),"normalized_branch_height_spans_75_percent_of_crack_width");
            check(matrix.determinant()>0,"branch_attachment_preserves_handedness");
            var moved=new PoseStack();moved.translate(2,3,4);moved.mulPose(Axis.XP.rotation(.6F));moved.scale(1.5F,1.5F,1.5F);
            var transformed=patch.branchPose(vertices(model,moved)).last().pose();
            var surfaceCenter=new Vector3f(center).fma(-.0015F,normal);
            var movedNormal=moved.last().normal().transform(new Vector3f(normal)).normalize();
            var expected=moved.last().pose().transformPosition(surfaceCenter).fma(.0015F,movedNormal);
            check(transformed.transformPosition(new Vector3f()).distance(expected)<.00002F,"branch_root_follows_entity_pose_without_applying_the_camera_twice");
            check(near(transformed.transformDirection(new Vector3f(0,1,0)).length(),.5625F),"branch_size_follows_entity_scaling");
        }
        for(boolean slim:new boolean[]{false,true})for(boolean outer:new boolean[]{false,true}) {
            var player=new PlayerModel<LivingEntity>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE,slim),64,64).bakeRoot(),slim);
            player.jacket.visible=player.leftSleeve.visible=player.rightSleeve.visible=player.leftPants.visible=player.rightPants.visible=outer;
            player.head.xRot=.7F;player.hat.copyFrom(player.head);
            var captured=new ErosionCrackLayer.SurfaceVertices();ErosionCrackLayer.capture(player,new PoseStack(),captured,0);
            check(captured.count==5*24,"only_five_exposed_body_and_limb_boxes_remain_both_head_layers_are_excluded");
            check(player.head.visible && player.hat.visible && player.body.visible && player.leftArm.visible
                && player.rightArm.visible && player.leftLeg.visible && player.rightLeg.visible && player.jacket.visible==outer
                && player.leftSleeve.visible==outer && player.rightSleeve.visible==outer && player.leftPants.visible==outer && player.rightPants.visible==outer,
                "capturing_cracks_restores_every_player_part_visibility_flag");
            for(int i=0;i<captured.count;i++)check(captured.data[i*6+1]>=-.016F,"no_captured_surface_belongs_to_the_player_head");
            var before=java.util.Arrays.copyOf(captured.data,captured.count*6);
            player.head.yRot=1.4F;player.hat.copyFrom(player.head);
            ErosionCrackLayer.capture(player,new PoseStack(),captured,0);
            check(java.util.Arrays.equals(before,java.util.Arrays.copyOf(captured.data,captured.count*6)),"turning_the_head_cannot_move_cracks_or_branches");
        }
    }
    private static float paperSize(ErosionCrackPatch.Mesh mesh,ErosionCrackPatch patch) {
        for(var fragment:patch.fragments)for(var a:fragment.corners())for(var b:fragment.corners()) {
            float distance=(float)Math.hypot(a.u()-b.u(),a.v()-b.v());
            if(distance>.01F)return position(mesh,fragment,a).distance(position(mesh,fragment,b))/distance;
        }
        throw new AssertionError("expected_a_nonempty_patch");
    }
    private static void randomSizeChecks(ErosionCrackPatch.Mesh mesh,ErosionCrackLayer.SurfaceVertices vertices) {
        float minimumPaper=1,maximumPaper=0,minimumBranch=1,maximumBranch=0;
        for(int seed=0;seed<64;seed++) {
            var patches=mesh.scatter(seed);var repeated=mesh.scatter(seed);
            int[] attempts={0};var retried=mesh.scatter(seed,patch -> ++attempts[0]%3==0);
            for(int i=0;i<4;i++) {
                float paper=paperSize(mesh,patches[i]);float branch=patches[i].branchPose(vertices).last().pose().transformDirection(new Vector3f(0,1,0)).length();
                check(paper>=.17F-.00002F && paper<=.34F+.00002F,"random_texture_width_stays_between_50_and_100_percent_of_the_previous_width");
                check(branch>=.1275F-.00002F && branch<=.255F+.00002F,"random_branch_height_stays_between_50_and_100_percent_of_the_previous_height");
                check(near(paper,paperSize(mesh,repeated[i])) && near(paper,paperSize(mesh,retried[i])),"texture_scale_stays_fixed_across_reconstruction_and_avoidance_retries");
                check(near(branch,repeated[i].branchPose(vertices).last().pose().transformDirection(new Vector3f(0,1,0)).length())
                    && near(branch,retried[i].branchPose(vertices).last().pose().transformDirection(new Vector3f(0,1,0)).length()),"branch_scale_is_fixed_per_entity_and_stage_slot");
                check(near(branch/.255F,paper/.34F),"tree_and_crack_share_the_same_random_scale_preventing_large_trees_with_tiny_cracks");
                minimumPaper=Math.min(minimumPaper,paper);maximumPaper=Math.max(maximumPaper,paper);
                minimumBranch=Math.min(minimumBranch,branch);maximumBranch=Math.max(maximumBranch,branch);
            }
        }
        check(minimumPaper<.18F && maximumPaper>.33F && minimumBranch<.14F && maximumBranch>.245F,
            "the_shared_random_scale_covers_the_requested_range_without_an_extra_global_reduction");
    }
    private static ErosionBranchClearance.Box obstacle(Vector3f center,float half) {
        return new ErosionBranchClearance.Box(center,new Vector3f[]{new Vector3f(1,0,0),new Vector3f(0,1,0),new Vector3f(0,0,1)},new Vector3f(half));
    }
    private static void pairedChecks() {
        var vertices=vertices(box(16,16,16),new PoseStack());var mesh=new ErosionCrackPatch.Mesh(vertices,new Matrix4f());
        var trunk=new ErosionBranchClearance(List.of(new ErosionBranchClearance.Box(new Vector3f(0,.5F,0),
            new Vector3f[]{new Vector3f(1,0,0),new Vector3f(0,1,0),new Vector3f(0,0,1)},new Vector3f(.04F,.5F,.04F))));
        var patch=mesh.wrap(0,.5F,.5F,0,.4F);var original=patch.branchPose(vertices).last().pose();
        var orphan=new ErosionCrackPatch(patch.fragments);var unpaired=new Capture();
        check(orphan.drawGrown(vertices,unpaired,0)==null && unpaired.points.isEmpty(),"a_complete_crack_without_a_branch_anchor_cannot_enter_paired_rendering");
        for(int frame=0;frame<8;frame++) {
            var paired=new Capture();var tree=patch.drawGrown(vertices,paired,frame);
            check(tree!=null && !paired.points.isEmpty(),"every_emitted_crack_frame_returns_the_exact_corresponding_tree_pose");
            check(tree.last().pose().equals(original,.00001F),"crack_animation_never_changes_or_loses_its_branch_pose");
        }
        var obstacle=List.of(obstacle(original.transformPosition(new Vector3f(0,.5F,0)),.035F));
        var moved=patch.clearBranchPose(vertices,trunk,obstacle);
        check(moved!=null && moved.last().pose().getTranslation(new Vector3f()).distance(original.getTranslation(new Vector3f()))>.05F,
            "the_pair_can_move_to_a_nearby_surface_location_when_rotating_the_central_trunk_cannot_avoid_an_obstacle");
        checkAttached(patch,vertices,moved,.4F);
        check(moved.last().pose().equals(patch.clearBranchPose(vertices,trunk,obstacle).last().pose(),.00001F),"the_last_safe_shared_placement_remains_stable");
        var trapped=List.of(obstacle(original.getTranslation(new Vector3f()),2));
        check(patch.clearBranchPose(vertices,trunk,trapped)==null && draw(new ErosionCrackPatch[]{patch},1,vertices).isEmpty(),
            "a_blocked_pair_hides_the_texture_together_with_its_branch");
        check(patch.clearBranchPose(vertices,trunk,List.of())!=null && !draw(new ErosionCrackPatch[]{patch},1,vertices).isEmpty(),
            "both_members_return_together_when_space_is_available");

        var offset=new ErosionBranchClearance(List.of(obstacle(new Vector3f(.5F,.5F,0),.1F)));
        var rotated=mesh.wrap(0,.5F,.5F,0,.4F);var initial=rotated.branchPose(vertices).last().pose();
        var block=List.of(obstacle(initial.transformPosition(new Vector3f(.5F,.5F,0)),.035F));
        var turned=rotated.clearBranchPose(vertices,offset,block);
        check(turned!=null && !initial.equals(turned.last().pose(),.00001F),"a_shared_rotation_avoids_an_obstacle_beside_a_side_branch");
        checkAttached(rotated,vertices,turned,.4F);

        var broad=mesh.wrap(0,.5F,.5F,0,.4F);var base=broad.branchPose(vertices).last().pose();
        var skinBlock=List.of(obstacle(base.transformPosition(new Vector3f(.5F,0,.5F)),.018F));
        check(trunk.clear(base,skinBlock) && !broad.surfaceClear(vertices,skinBlock),"texture_only_obstruction_is_detected_even_when_the_branch_has_room");
        var clear=broad.clearBranchPose(vertices,trunk,skinBlock);
        check(clear!=null,"a_texture_only_obstruction_can_be_avoided_by_moving_or_rotating_the_whole_pair");
        checkAttached(broad,vertices,clear,.4F);
        var points=draw(new ErosionCrackPatch[]{broad},1,vertices);
        for(int i=0;i<points.size();i+=4) {
            var a=points.get(i);var b=points.get(i+1);var c=points.get(i+2);
            check(!skinBlock.getFirst().intersectsTriangle(new Vector3f(a.x,a.y,a.z),new Vector3f(b.x,b.y,b.z),new Vector3f(c.x,c.y,c.z)),
                "the_selected_texture_footprint_avoids_the_obstacle_not_just_its_center");
        }
    }
    private static void checkAttached(ErosionCrackPatch patch,ErosionCrackLayer.SurfaceVertices vertices,PoseStack pose,float side) {
        var points=draw(new ErosionCrackPatch[]{patch},1,vertices);var origin=pose.last().pose().getTranslation(new Vector3f());
        var axis=pose.last().pose().transformDirection(new Vector3f(1,0,0)).normalize();
        boolean centered=false;
        for(var point:points) {
            float actual=(point.u*32-.5F)/31;
            float expected=.5F+new Vector3f(point.x,point.y,point.z).sub(origin).dot(axis)/side;
            check(near(actual,expected),"texture_u_direction_rotates_with_the_branch_and_keeps_its_physical_scale");
        }
        for(int i=0;i<points.size();i+=4) {
            var a=points.get(i);var b=points.get(i+1);var c=points.get(i+2);
            float denominator=(b.v-c.v)*(a.u-c.u)+(c.u-b.u)*(a.v-c.v);
            if(Math.abs(denominator)<1E-8F)continue;
            float first=((b.v-c.v)*(.5F-c.u)+(c.u-b.u)*(.0625F-c.v))/denominator;
            float second=((c.v-a.v)*(.5F-c.u)+(a.u-c.u)*(.0625F-c.v))/denominator,third=1-first-second;
            if(first<-.00001F || second<-.00001F || third<-.00001F)continue;
            var center=new Vector3f(a.x,a.y,a.z).mul(first).fma(second,new Vector3f(b.x,b.y,b.z)).fma(third,new Vector3f(c.x,c.y,c.z));
            check(center.distance(origin)<.0006F,"crack_uv_center_follows_the_branch_root_after_avoidance");centered=true;
        }
        check(centered,"the_active_texture_still_contains_the_shared_root_center");
    }
    private static boolean near(float a,float b) {return Math.abs(a-b)<.00002F;}
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
}
