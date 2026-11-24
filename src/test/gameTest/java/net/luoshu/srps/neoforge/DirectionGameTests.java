package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;

@GameTestHolder("srps_direction")
@PrefixGameTestTemplate(false)
public final class DirectionGameTests {
    @GameTest(template="empty") public static void lookDirectionUsesInputEntities(GameTestHelper h) {
        for(int mode=0;mode<3;mode++) {
            var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"LookDirectionCheck"));
            var center=Vec3.atCenterOf(h.absolutePos(new BlockPos(4,4,4)));
            player.setPos(center.x,center.y,center.z);player.setYRot(0);player.setXRot(-30);
            PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);
            MainPathManager.select(player,SrpsPaths.TRAILBLAZE);PathData.setImaginaryEnergy(player,100);
            var west=h.spawn(EntityType.ZOMBIE,new BlockPos(2,4,4));
            var east=h.spawn(EntityType.ZOMBIE,new BlockPos(6,4,4));
            west.setNoAi(true);east.setNoAi(true);
            west.setPos(center.x-2,center.y,center.z);east.setPos(center.x+2,center.y,center.z);
            west.setYRot(90);west.setXRot(30);east.setYRot(-90);east.setXRot(-45);
            west.setDeltaMovement(Vec3.ZERO);east.setDeltaMovement(Vec3.ZERO);
            var look=new PathAbilityDesign.Node("look",DIRECTION,0,0,1);
            var input=PathAbilityExecution.Frame.empty().withTargets(List.of(west,east)).withValue(2.0).withCharge("stored");
            int count=0;
            for(var frame:DIRECTION.definition().executeFrames(null,look,input)) {
                h.assertTrue(frame.targets().size()==1 && frame.targets().getFirst()==input.targets().get(count),"look_direction_keeps_each_entity_paired_with_its_direction");
                h.assertTrue(frame.direction().distanceTo(frame.targets().getFirst().getLookAngle())<1e-8,"look_direction_uses_entity_yaw_and_pitch");
                h.assertTrue(frame.value().equals(input.value()) && frame.charge().equals(input.charge()),"look_direction_preserves_other_parameters");
                count++;
            }
            h.assertTrue(count==2 && !input.hasDirection() && input.targets().size()==2,"look_direction_does_not_mutate_the_input_frame");
            var nodes=new ArrayList<PathAbilityDesign.Node>();
            if(mode==1)nodes.add(new PathAbilityDesign.Node("target",OTHER,0,0));
            if(mode==2)nodes.add(new PathAbilityDesign.Node("range",RANGE,0,0).withRange(new PathAbilityDesign.RangeSettings(3,false,true)));
            nodes.add(look);
            if(mode==0)nodes.add(new PathAbilityDesign.Node("target",OTHER,0,0));
            nodes.add(new PathAbilityDesign.Node("motion",MOTION,0,0,1));
            var edges=new ArrayList<PathAbilityDesign.Edge>();
            for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
            var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
            rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
            player.setData(SrpsPathData.NODE_UNLOCKS,nodes.stream().flatMap(node -> PathNodeUnlocks.plan(node.kind()).branches().stream())
                .map(PathNodeUnlocks.Branch::id).collect(java.util.stream.Collectors.toUnmodifiableSet()));
            PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,new PathAbilityDesign.Graph(nodes,edges),rules);
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,west,1);
            var expected=(mode==0?player.getLookAngle():west.getLookAngle()).normalize().scale(.5);
            h.assertTrue(west.getDeltaMovement().distanceTo(expected)<1e-8,"look_direction_defaults_to_player_only_without_input_entities_"+mode+"_"+west.getDeltaMovement()+"_"+expected);
            h.assertTrue(east.getDeltaMovement().distanceTo(mode==2?east.getLookAngle().normalize().scale(.5):Vec3.ZERO)<1e-8,"range_targets_receive_their_own_look_direction");
            west.discard();east.discard();PathAbilityMovement.clear(player);
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void radialMotion(GameTestHelper h) {
        for(boolean repel:List.of(false,true))for(boolean horizontal:List.of(false,true))for(int legacyPreset=0;legacyPreset<2;legacyPreset++) {
            var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"DirectionCheck"));
            var center=Vec3.atCenterOf(h.absolutePos(new BlockPos(4,4,4)));
            player.setPos(center.x,center.y,center.z);
            PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);
            MainPathManager.select(player,SrpsPaths.TRAILBLAZE);
            var nodes=new ArrayList<PathAbilityDesign.Node>();
            nodes.add(new PathAbilityDesign.Node("self",SELF,0,0));
            nodes.add(new PathAbilityDesign.Node("position",ENTITY_POSITION,0,0));
            nodes.add(new PathAbilityDesign.Node("range",RANGE,0,0).withRange(new PathAbilityDesign.RangeSettings(3,false,true)));
            nodes.add(new PathAbilityDesign.Node("toward",DIRECTION,0,0,6));
            if(horizontal)nodes.add(new PathAbilityDesign.Node("horizontal",DIRECTION,0,0,2));
            if(repel)nodes.add(new PathAbilityDesign.Node("reverse",DIRECTION,0,0,5));
            nodes.add(new PathAbilityDesign.Node("motion",MOTION,0,0,legacyPreset));
            var edges=new ArrayList<PathAbilityDesign.Edge>();
            for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
            var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
            rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
            player.setData(SrpsPathData.NODE_UNLOCKS,nodes.stream().flatMap(node -> PathNodeUnlocks.plan(node.kind()).branches().stream())
                .map(PathNodeUnlocks.Branch::id).collect(java.util.stream.Collectors.toUnmodifiableSet()));
            PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,new PathAbilityDesign.Graph(nodes,edges),rules);
            var west=h.spawn(EntityType.ZOMBIE,new BlockPos(2,3,4));
            var east=h.spawn(EntityType.ZOMBIE,new BlockPos(6,3,4));
            var coincident=h.spawn(EntityType.ZOMBIE,new BlockPos(4,4,4));
            var outside=h.spawn(EntityType.ZOMBIE,new BlockPos(8,4,4));
            var protectedTarget=h.spawn(EntityType.ZOMBIE,new BlockPos(4,3,4));
            var targets=List.of(west,east,coincident,outside,protectedTarget);
            west.setPos(center.x-2,center.y-1,center.z);east.setPos(center.x+2,center.y-1,center.z);
            coincident.setPos(center.x,center.y,center.z);outside.setPos(center.x+4,center.y,center.z);
            protectedTarget.setInvulnerable(true);
            var before=new Vec3(.1,.2,.3);
            for(var target:targets) {target.setNoAi(true);target.setDeltaMovement(before);}
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,west,1);
            for(var target:List.of(west,east)) {
                var direction=center.subtract(target.position());
                if(horizontal)direction=direction.multiply(1,0,1);
                var expected=direction.normalize().scale(repel?-.5:.5);
                h.assertTrue(target.getDeltaMovement().distanceTo(expected)<1e-8,"both_legacy_presets_replace_each_targets_radial_velocity");
            }
            for(var target:List.of(coincident,outside,protectedTarget))h.assertTrue(target.getDeltaMovement().distanceTo(before)<1e-8,"coincident_outside_and_protected_targets_remain_unchanged");
            var first=west.getDeltaMovement();
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,west,1);
            h.assertTrue(west.getDeltaMovement().distanceTo(first)<1e-8,"the_motion_node_retains_its_cooldown");
            for(var target:targets)target.discard();
            PathAbilityMovement.clear(player);
        }
        h.succeed();
    }
}
