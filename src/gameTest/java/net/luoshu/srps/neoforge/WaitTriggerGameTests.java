package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;

// 验证跨 tick 的真实效果、源接口冷却和编辑后的任务取消。
@GameTestHolder("srps_wait")
@PrefixGameTestTemplate(false)
public final class WaitTriggerGameTests {
    @GameTest(template="empty",timeoutTicks=180) public static void delayedTrigger(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"WaitCheck")) {
            @Override public boolean hasDisconnected() {return false;}
        };
        PathRewards.unlock(player,SrpsPaths.ABUNDANCE);PathData.setLevel(player,SrpsPaths.ABUNDANCE,100);
        player.setHealth(4);
        var nodes=List.of(new PathAbilityDesign.Node("value",EVENT_VALUE,0,0),
            new PathAbilityDesign.Node("self",SELF,0,0),new PathAbilityDesign.Node("wait",WAIT_TRIGGER,0,0),
            new PathAbilityDesign.Node("heal",HEAL,0,0));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
        rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        var graph=new PathAbilityDesign.Graph(nodes,edges);
        PathAbilityCircuits.applyPreset(player,SrpsPaths.ABUNDANCE,graph,rules);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,2);
        h.assertTrue(player.getHealth()==4,"Wait does not execute its result immediately");
        h.runAfterDelay(19,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(player.getHealth()==4,"Result remains suspended before twenty ticks");
        });
        h.runAfterDelay(20,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(player.getHealth()==6,"Continuation preserves event value and target");
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,5);
        });
        h.runAfterDelay(39,() -> PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,5));
        h.runAfterDelay(40,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(player.getHealth()==6,"Source rejects events during cooldown");
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,3);
        });
        h.runAfterDelay(60,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(player.getHealth()==9,"Source resumes at the twenty-tick cooldown boundary");
        });
        h.runAfterDelay(80,() -> {
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,5);
            PathAbilityCircuits.applyPreset(player,SrpsPaths.ABUNDANCE,graph,rules);
        });
        h.runAfterDelay(100,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(player.getHealth()==9,"Editing cancels the old continuation");
            h.assertTrue(player.getData(SrpsPathData.CIRCUIT_STATE).sourceReady(SrpsPaths.ABUNDANCE,0,PathRewards.time(player)),"Canceled work does not lock its source");
            h.succeed();
        });
    }
}
