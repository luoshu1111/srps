package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;

// 验证范围内真实实体的逐目标方向、运动模式与原有保护。
@GameTestHolder("srps_direction")
@PrefixGameTestTemplate(false)
public final class DirectionGameTests {
    @GameTest(template="empty") public static void radialMotion(GameTestHelper h) {
        for(boolean repel:List.of(false,true))for(boolean horizontal:List.of(false,true))for(int mode=0;mode<2;mode++) {
            var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"DirectionCheck"));
            var center=Vec3.atCenterOf(h.absolutePos(new BlockPos(4,4,4)));
            player.setPos(center.x,center.y,center.z);
            PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);
            MainPathManager.select(player,SrpsPaths.TRAILBLAZE);
            var nodes=new ArrayList<PathAbilityDesign.Node>();
            nodes.add(new PathAbilityDesign.Node("position",ENTITY_POSITION,0,0));
            nodes.add(new PathAbilityDesign.Node("range",RANGE,0,0).withRange(new PathAbilityDesign.RangeSettings(3,false,true)));
            nodes.add(new PathAbilityDesign.Node("toward",DIRECTION,0,0,6));
            if(horizontal)nodes.add(new PathAbilityDesign.Node("horizontal",DIRECTION,0,0,2));
            if(repel)nodes.add(new PathAbilityDesign.Node("reverse",DIRECTION,0,0,5));
            nodes.add(new PathAbilityDesign.Node("motion",MOTION,0,0,mode));
            var edges=new ArrayList<PathAbilityDesign.Edge>();
            for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
            var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
            rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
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
                var expected=direction.normalize().scale(repel?-1:1);
                if(mode==0)expected=before.add(expected);
                h.assertTrue(target.getDeltaMovement().distanceTo(expected)<1e-8,"Each target receives its own radial direction and motion mode");
            }
            for(var target:List.of(coincident,outside,protectedTarget))h.assertTrue(target.getDeltaMovement().distanceTo(before)<1e-8,"Coincident, outside and protected targets remain unchanged");
            var first=west.getDeltaMovement();
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,west,1);
            h.assertTrue(west.getDeltaMovement().distanceTo(first)<1e-8,"The motion node retains its cooldown");
            for(var target:targets)target.discard();
            PathAbilityMovement.clear(player);
        }
        h.succeed();
    }
}
