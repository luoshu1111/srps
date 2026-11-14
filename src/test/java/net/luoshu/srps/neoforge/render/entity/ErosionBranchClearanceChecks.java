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
        var textureU=new ArrayList<Float>();
        java.util.Map<String,ErosionBranchClearance.Box> bounds;
        try(var reader=new InputStreamReader(java.util.Objects.requireNonNull(ErosionBranchClearanceChecks.class.getResourceAsStream(
            "/assets/srps/models/entity/erosion_branch.json")),StandardCharsets.UTF_8)) {
            bounds=ErosionBranchClearance.branchBounds(reader);
        }catch(java.io.IOException exception) {throw new AssertionError(exception);}
        var names=new ArrayList<>(bounds.keySet());
        float branchMaximum=Float.NEGATIVE_INFINITY;String object="",material="";int outlines=0,cores=0,leaves=0;
        try(var stream=ErosionBranchClearanceChecks.class.getResourceAsStream("/assets/srps/models/entity/erosion_branch.obj");
            var reader=new BufferedReader(new InputStreamReader(java.util.Objects.requireNonNull(stream),StandardCharsets.UTF_8))) {
            for(String line;(line=reader.readLine())!=null;) {
                String[] parts=line.split("\\s+");
                if(parts[0].equals("o")) {
                    object=parts[1];if(object.startsWith("ginkgo_"))names.add(object);
                    if(object.startsWith("negative_outline_"))outlines++;
                    if(object.startsWith("branch_core_"))cores++;
                    if(object.startsWith("ginkgo_"))leaves++;
                }
                if(parts[0].equals("v")) {
                    var point=new Vector3f(Float.parseFloat(parts[1]),Float.parseFloat(parts[2]),Float.parseFloat(parts[3]));positions.add(point);
                    if(object.startsWith("negative_outline_"))branchMaximum=Math.max(branchMaximum,point.y);
                }
                if(parts[0].equals("usemtl"))material=parts[1];
                if(parts[0].equals("vt"))textureU.add(Float.parseFloat(parts[1]));
                if(parts[0].equals("f")) {
                    var face=new Vector3f[parts.length-1];var center=new Vector3f();boolean leaf=object.startsWith("ginkgo_");
                    boolean leafUv=material.equals("static_solid");
                    for(int i=1;i<parts.length;i++)leafUv&=textureU.get(Integer.parseInt(parts[i].split("/")[1])-1)<=34F/64+1E-6F;
                    check(leafUv==leaf,"only_leaf_quads_occupy_the_left_static_region_used_by_collision_extraction");
                    if(leaf) {for(int i=positions.size()-8;i<positions.size();i++)center.add(positions.get(i));center.div(8);}
                    else center.set(bounds.get(object).center());
                    for(int i=1;i<parts.length;i++) {
                        var point=positions.get(Integer.parseInt(parts[i].split("/")[0])-1);face[i-1]=point;
                        if(leaf)vertices.addVertex(point.x,point.y,point.z);
                    }
                    float winding=new Vector3f(face[1]).sub(face[0]).cross(new Vector3f(face[2]).sub(face[0])).dot(new Vector3f(face[0]).sub(center));
                    check(object.startsWith("negative_outline_")?winding<0:winding>0,
                        "negative_outlines_face_inward_solid_branches_and_both_sides_of_the_leaves_face_outward");
                    if(!leaf) {
                        var centroid=new Vector3f();for(var point:face)centroid.add(point);centroid.div(face.length);
                        String prefix=object.startsWith("negative_outline_")?"negative_outline_":"branch_core_";
                        for(var entry:bounds.entrySet())if(entry.getKey().startsWith(prefix) && !entry.getKey().equals(object)) {
                            var box=entry.getValue();var delta=new Vector3f(centroid).sub(box.center());boolean inside=true;
                            for(int axis=0;axis<3;axis++)inside&=Math.abs(delta.dot(box.axes()[axis]))<box.half().get(axis)-1E-6F;
                            check(!inside,"clipped_branch_and_outline_surfaces_never_retain_interior_intersection_faces");
                        }
                    }
                }
            }
        }catch(java.io.IOException exception) {throw new AssertionError(exception);}
        check(outlines==14 && cores==14 && leaves==8*15 && vertices.count==120*24 && bounds.size()==28,
            "clipped_surfaces_preserve_original_branch_bounds_and_eight_complete_fifteen_part_leaves");
        float minimum=Float.POSITIVE_INFINITY,maximum=Float.NEGATIVE_INFINITY;
        for(var point:positions) {minimum=Math.min(minimum,point.y);maximum=Math.max(maximum,point.y);}
        check(Math.abs(minimum)<1E-6F && Math.abs(branchMaximum-1)<1E-6F && maximum>1 && maximum<1.25F,
            "the_branch_keeps_its_original_normalized_height_and_skin_contact_while_the_leaves_extend_its_tips");
        var boxes=new ArrayList<>(bounds.values());boxes.addAll(ErosionBranchClearance.boxes(vertices));int[] attachments={4,5,8,10,13,7,11,12};
        for(int i=0;i<attachments.length;i++) {
            var stem=boxes.get(names.indexOf("ginkgo_"+(i+1)+"_15"));
            var branch=boxes.get(names.indexOf(String.format(java.util.Locale.ROOT,"branch_core_%02d",attachments[i])));
            check(stem.intersects(branch),"each_curved_leaf_stem_intersects_its_solid_branch_instead_of_floating_beside_the_negative_outline");
        }
        return new ErosionBranchClearance(boxes);
    }
    static void run() {
        materialChecks();
        var large=box(0,0,0,1,1,1);var inside=box(.3F,0,0,.1F,.1F,.1F);
        check(large.intersects(inside) && inside.intersects(large),"fully_contained_geometry_is_detected_even_without_crossing_surface_triangles");
        var bar=box(0,0,0,1,.05F,.05F);var crossing=bar.transform(new Matrix4f().rotateY((float)Math.PI/2));
        check(bar.intersects(crossing),"crossing_edges_collide_even_if_no_box_corner_lies_inside_the_other_box");
        check(!bar.intersects(bar.transform(new Matrix4f().translate(0,.12F,0))),"nearby_separated_geometry_remains_visible");
        var camera=new Matrix4f().translation(5,-3,7).rotateXYZ(.2F,.6F,-.4F).scale(1.7F);
        check(bar.transform(camera).intersects(crossing.transform(camera)),"collision_detection_is_invariant_under_camera_and_entity_transforms");
        check(!bar.transform(camera).intersects(bar.transform(new Matrix4f(camera).translate(0,.12F,0))),"rotated_separation_remains_independent_of_the_camera");

        check(large.intersectsTriangle(new Vector3f(-2,0,-2),new Vector3f(2,0,-2),new Vector3f(0,0,2)),
            "a_crack_crossing_a_body_part_is_detected_even_when_all_triangle_corners_are_outside");
        check(!large.intersectsTriangle(new Vector3f(-2,1.001F,-2),new Vector3f(2,1.001F,-2),new Vector3f(0,1.001F,2)),
            "a_crack_offset_above_its_own_skin_is_not_falsely_obstructed");

        var imported=importedBranch();growthChecks(imported);int visible=0,obstructed=0;
        for(boolean slim:new boolean[]{false,true})for(boolean outer:new boolean[]{false,true})for(int seed=0;seed<12;seed++) {
            var player=new PlayerModel<LivingEntity>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE,slim),64,64).bakeRoot(),slim);
            player.jacket.visible=player.leftSleeve.visible=player.rightSleeve.visible=player.leftPants.visible=player.rightPants.visible=outer;
            var surfaces=new ErosionCrackLayer.SurfaceVertices();var all=new ErosionCrackLayer.SurfaceVertices();var pose=new PoseStack();
            ErosionCrackLayer.capture(player,pose,surfaces,0);all.clear();player.renderToBuffer(pose,all,0,0,-1);
            var body=ErosionBranchClearance.boxes(all);var mesh=new ErosionCrackPatch.Mesh(surfaces,new Matrix4f());
            check(body.size()==(outer?12:7),"body_obstacles_retain_the_head_even_though_player_crack_placement_excludes_it");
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
                    visible++;check(imported.clear(safe.last().pose(),body),"no_rendered_branch_intersects_the_animated_body_arms_legs_or_head");
                    var original=patch.branchPose(surfaces).last().pose();
                    check(Math.abs(original.determinant()-safe.last().pose().determinant())<1E-6F,"collision_avoidance_keeps_the_user_approved_branch_size");
                    var painted=new ErosionCrackLayer.SurfaceVertices();painted.clear();patch.draw(surfaces,painted,0);
                    check(painted.count>0,"every_visible_branch_also_renders_its_paired_crack");
                    for(int i=0;i<painted.count;i+=4) {
                        var a=point(painted,i);var b=point(painted,i+1);var c=point(painted,i+2);
                        for(var obstacle:body)check(!obstacle.intersectsTriangle(a,b,c),"every_rendered_crack_fragment_also_avoids_the_animated_body");
                    }
                }
            }
        }
        check(obstructed>0 && visible>700,"regression_exercises_formerly_intersecting_roots_and_retains_most_branches_during_movement");
        var cubes=new MeshDefinition();
        cubes.getRoot().addOrReplaceChild("body",CubeListBuilder.create().addBox(0,0,0,16,16,16),PartPose.ZERO);
        cubes.getRoot().addOrReplaceChild("limb",CubeListBuilder.create().addBox(0,0,0,16,16,16),PartPose.offset(16,0,0));
        var model=LayerDefinition.create(cubes,64,64).bakeRoot();var vertices=new ErosionCrackLayer.SurfaceVertices();vertices.clear();model.render(new PoseStack(),vertices,0,0,-1);
        var mesh=new ErosionCrackPatch.Mesh(vertices,new Matrix4f());int face=-1;
        for(int i=0;i<vertices.count/4;i++)if(vertices.data[i*24+3]>.9F && Math.abs(vertices.data[i*24]-1)<1E-6F)face=i;
        check(face>=0,"find_an_inward_facing_attachment_beside_another_model_part");
        check(mesh.wrap(face,.5F,.5F,0,.5F).clearBranchPose(vertices,imported,ErosionBranchClearance.boxes(vertices))==null,
            "a_branch_on_a_non_player_model_cannot_emerge_through_the_neighboring_solid_part");
        System.out.println("branch_clearance_checks_passed_imported_geometry_paired_crack_clearance_limb_motion_and_head_obstacles");
    }
    private static void materialChecks() {
        try(var material=ErosionBranchClearanceChecks.class.getResourceAsStream("/assets/srps/models/entity/erosion_branch.mtl");
            var texture=ErosionBranchClearanceChecks.class.getResourceAsStream("/assets/srps/textures/entities/erosion_branch.png");
            var staticTexture=ErosionBranchClearanceChecks.class.getResourceAsStream("/assets/srps/textures/entities/erosion_branch_static.png")) {
            String mtl=new String(java.util.Objects.requireNonNull(material).readAllBytes(),StandardCharsets.UTF_8);
            check(mtl.lines().filter(line -> line.startsWith("newmtl ")).count()==3,
                "static_bark_caps_and_leaves_share_one_material_animated_cracks_and_outlines_share_one_sprite");
            check(mtl.lines().filter(line -> line.equals("Ka 1 1 1")).count()==3 && mtl.contains("neoforge_TintIndex 1"),
                "all_materials_retain_emissive_lighting_and_only_negative_outlines_select_the_translucent_pass");
            byte[] png=java.util.Objects.requireNonNull(texture).readAllBytes();
            byte[] staticPng=java.util.Objects.requireNonNull(staticTexture).readAllBytes();
            check(png.length+staticPng.length<4096,"split_static_and_animated_textures_together_remain_below_4_kib");
            var image=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
            var still=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(staticPng));
            check(image.getWidth()==32 && image.getHeight()==48*16,"animated_cracks_and_glow_use_sixteen_32_by_48_frames");
            check(still.getWidth()==64 && still.getHeight()==48,"static_bark_leaves_and_caps_are_stored_once");
            check(ErosionBranchClearanceChecks.class.getResource("/assets/srps/textures/entities/erosion_branch_static.png.mcmeta")==null,
                "static_pixels_are_not_uploaded_as_an_animation");
            var alpha=new java.util.HashSet<Integer>();var frames=new java.util.HashSet<Integer>();
            for(int frame=0;frame<16;frame++) {
                frames.add(java.util.Arrays.hashCode(image.getRGB(0,frame*48,32,48,null,0,32)));
                for(int y=0;y<28;y++)for(int x=0;x<24;x++) {
                    int crack=image.getRGB(x,y+frame*48),bark=still.getRGB(x+36,y+18);
                    int crackAlpha=crack>>>24,barkAlpha=bark>>>24;
                    check((crackAlpha==0 || crackAlpha==255) && crackAlpha+barkAlpha==255,
                        "static_bark_and_moving_cracks_are_complementary_cutouts_without_overlapping_or_missing_pixels");
                    if(crackAlpha!=0)check((crack>>>8&255)>(crack>>>16&255) && (crack&255)>(crack>>>16&255),
                        "the_animated_crack_area_contains_only_cyan_pixels_and_no_repeated_bark");
                    if(barkAlpha!=0)check((bark>>>16&255)>=(bark>>>8&255),"bark_pixels_remain_in_the_static_yellow_white_texture");
                }
                for(int y=0;y<46;y++)for(int x=24;x<32;x++) {
                    int value=image.getRGB(x,y+frame*48)>>>24;
                    alpha.add(value);check(value==166,"negative_outlines_use_uniform_translucency_without_rasterized_seam_masks");
                }
            }
            check(alpha.size()==1 && alpha.contains(166),"all_outline_faces_share_one_small_flow_strip");
            check(frames.size()==16,"whole_branch_glow_advances_through_sixteen_distinct_frames");
        }catch(java.io.IOException exception) {throw new AssertionError(exception);}
    }
    private static Vector3f point(ErosionCrackLayer.SurfaceVertices vertices,int index) {
        return new Vector3f(vertices.data[index*6],vertices.data[index*6+1],vertices.data[index*6+2]);
    }
    private static void growthChecks(ErosionBranchClearance imported) {
        var outward=new Matrix4f().translation(1,0,0).rotateZ(-(float)Math.PI/2);
        var inward=new Matrix4f().translation(1,0,0).rotateZ((float)Math.PI/2);
        check(ErosionBranchClearance.outward(outward,new Vector3f()) && !ErosionBranchClearance.outward(inward,new Vector3f()),
            "growth_rejects_inward_facing_surfaces_even_if_an_inner_gap_currently_has_room");
        int accepted=0;
        for(boolean slim:new boolean[]{false,true})for(int seed=0;seed<16;seed++) {
            var player=new PlayerModel<LivingEntity>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE,slim),64,64).bakeRoot(),slim);
            var surfaces=new ErosionCrackLayer.SurfaceVertices();var all=new ErosionCrackLayer.SurfaceVertices();var pose=new PoseStack();
            ErosionCrackLayer.capture(player,pose,surfaces,0);all.clear();player.renderToBuffer(pose,all,0,0,-1);
            var body=ErosionBranchClearance.boxes(all);var center=ErosionBranchClearance.bodyCenter(body);
            var camera=new Matrix4f().translation(4,-2,7).rotateXYZ(.3F,.7F,.2F).scale(1.3F);
            check(camera.transformPosition(new Vector3f(center)).distance(ErosionBranchClearance.bodyCenter(body.stream().map(box -> box.transform(camera)).toList()))<.00001F,
                "the_outward_preference_does_not_change_with_camera_orientation");
            var mesh=new ErosionCrackPatch.Mesh(surfaces,new Matrix4f());var patches=new ErosionCrackPatch[4];
            var occupied=new ArrayList<ErosionBranchClearance.Growth>();int[] counts=new int[4];
            for(int slot=0;slot<4;slot++) {
                var patch=mesh.scatter(seed,slot,candidate -> candidate.clearBranchPose(surfaces,imported,body,occupied,center)!=null);
                patches[slot]=patch;var born=patch.grownBranchPose(surfaces);
                if(born==null) {check(patch.fragments.isEmpty(),"an_invalid_birth_candidate_is_discarded_instead_of_cached_as_a_fallback");continue;}
                check(ErosionBranchClearance.outward(born.last().pose(),center) && imported.clear(born.last().pose(),body),
                    "every_generated_branch_starts_outside_the_body_and_points_away_from_the_body_center");
                var growth=patch.reserve(imported,born);
                for(var previous:occupied) {
                    check(growth.center().distance(previous.center())+1E-6F>=(growth.radius()+previous.radius())*1.15F,
                        "every_new_pair_leaves_a_gap_beyond_both_crack_footprints");
                    check(imported.clear(born.last().pose(),previous.boxes()),"new_branches_do_not_intersect_earlier_branches");
                }
                occupied.add(growth);accepted++;
                var painted=new ErosionCrackLayer.SurfaceVertices();painted.clear();patch.draw(surfaces,painted,0);counts[slot]=painted.count;
                check(counts[slot]>0,"only_successful_births_render_their_paired_crack");
            }
            var rejected=mesh.scatter(seed,0,candidate -> false);var nothing=new ErosionCrackLayer.SurfaceVertices();nothing.clear();rejected.draw(surfaces,nothing,0);
            check(rejected.grownBranchPose(surfaces)==null && nothing.count==0,"exhausting_all_spawn_attempts_never_renders_the_first_rejected_candidate");
            for(int frame=0;frame<20;frame++) {
                float angle=(float)Math.sin(frame*.3F);
                player.leftArm.xRot=angle;player.rightArm.xRot=-angle;player.leftLeg.xRot=-angle*.6F;player.rightLeg.xRot=angle*.6F;
                player.leftSleeve.copyFrom(player.leftArm);player.rightSleeve.copyFrom(player.rightArm);
                player.leftPants.copyFrom(player.leftLeg);player.rightPants.copyFrom(player.rightLeg);
                ErosionCrackLayer.capture(player,pose,surfaces,0);
                for(int slot=0;slot<4;slot++) {
                    var painted=new ErosionCrackLayer.SurfaceVertices();painted.clear();var tree=patches[slot].drawGrown(surfaces,painted,frame&7);
                    check((tree!=null)==(counts[slot]>0) && painted.count==counts[slot],
                        "born_pairs_remain_visible_through_animation_rejected_births_remain_absent_without_blinking_or_rerolling");
                }
            }
        }
        check(accepted>=48,"strict_spacing_and_outward_checks_still_allow_useful_growth_on_both_player_models");
        System.out.println("growth_checks_passed_strict_birth_rejection_outward_placement_separated_pairs_and_persistent_visibility");
    }
    private static void check(boolean condition,String message) {if(!condition)throw new AssertionError(message);}
}
