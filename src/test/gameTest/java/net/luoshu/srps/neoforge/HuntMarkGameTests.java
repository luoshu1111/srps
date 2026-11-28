package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.system.path.hunt.HuntMark;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("srps_hunt")
@PrefixGameTestTemplate(false)
public final class HuntMarkGameTests {
    @GameTest(template="empty") public static void hitCircuits(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"HuntCircuit"));
        var path=SrpsPaths.HUNT;
        PathRewards.unlock(player,path);
        PathData.setLevel(player,path,100);
        MainPathManager.select(player,path);
        var apply=new PathAbilityDesign.Node("mark",SrpsAbilityNodes.APPLY_HUNT_MARK,0,0);
        var detonate=new PathAbilityDesign.Node("detonate",SrpsAbilityNodes.DETONATE_HUNT_MARK,0,0);
        player.setData(SrpsPathData.NODE_UNLOCKS,Set.of("apply_hunt_mark/node","detonate_hunt_mark/node"));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
        rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        rules.set(1,new PathAbilityRule(SrpsTriggers.MARKED_HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(List.of(apply,detonate),List.of(
            new PathAbilityDesign.Edge("root.0","mark"),new PathAbilityDesign.Edge("root.1","detonate"))),rules);
        var target=h.spawn(EntityType.COW,1,1,1);
        var source=target.damageSources().playerAttack(player);
        target.hurt(source,1);
        h.assertTrue(HuntMark.current(target).stacks()==1,"First hit only applies a mark");
        h.runAfterDelay(25,() -> {
            float before=target.getHealth();
            target.hurt(source,1);
            h.assertTrue(HuntMark.current(target).stacks()==0 && before-target.getHealth()>1,"Second hit detonates after ordinary damage");
            h.succeed();
        });
    }

    @GameTest(template="empty") public static void sharedMarkSettlement(GameTestHelper h) {
        var target=h.spawn(EntityType.COW,1,1,1);
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"HuntCheck"));
        for(int i=0;i<20;i++)HuntMark.apply(target,5);
        h.assertTrue(HuntMark.apply(target,5)==0,"Stack cap");
        var full=HuntMark.current(target);
        h.assertTrue(full.at(full.decayAt()).stacks()==99 && full.at(full.decayAt()+9900).stacks()==0,"Catch-up decay");
        target.invulnerableTime=20;
        target.getAttribute(Attributes.ARMOR).setBaseValue(16);
        double damage=HuntMark.detonate(player,target);
        h.assertTrue(damage>0 && damage<target.getMaxHealth(),"Bypass hit cooldown and retain armor reduction: "+damage);
        h.assertTrue(HuntMark.current(target).stacks()==0,"Consume on damage");
        HuntMark.apply(target,1);
        target.setInvulnerable(true);
        h.assertTrue(HuntMark.detonate(player,target)==0 && HuntMark.current(target).stacks()==1,"Keep stacks on immunity");
        for(int n:new int[]{1,25,26,50,51,75,76,100})
            h.assertTrue(new HuntMark(n,0,0).interval()==(n<=25?100:n<=50?80:n<=75?60:40),"Pulse boundary");
        h.runAfterDelay(10,() -> {
            HuntMark.apply(target,1);
            h.assertTrue(HuntMark.current(target).decayAt()==h.getLevel().getGameTime()+100,"Refresh decay on reapplication");
            h.succeed();
        });
    }
}
