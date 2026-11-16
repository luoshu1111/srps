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

@GameTestHolder("srps_wait")
@PrefixGameTestTemplate(false)
public final class WaitTriggerGameTests {
    @GameTest(template="empty",timeoutTicks=180) public static void delayedTrigger(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"WaitCheck")) {
            @Override public boolean hasDisconnected() {return false;}
        };
        PathRewards.unlock(player,SrpsPaths.ABUNDANCE);PathData.setLevel(player,SrpsPaths.ABUNDANCE,100);
        net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager.select(player,SrpsPaths.ABUNDANCE);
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
        h.assertTrue(player.getHealth()==4,"wait_does_not_execute_its_result_immediately");
        h.runAfterDelay(19,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(player.getHealth()==4,"result_remains_suspended_before_twenty_ticks");
        });
        h.runAfterDelay(20,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(player.getHealth()==6,"continuation_preserves_event_value_and_target");
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,5);
        });
        h.runAfterDelay(39,() -> PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,5));
        h.runAfterDelay(40,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(player.getHealth()==6,"source_rejects_events_during_cooldown");
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,3);
        });
        h.runAfterDelay(60,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(player.getHealth()==9,"source_resumes_at_the_twenty_tick_cooldown_boundary");
        });
        h.runAfterDelay(80,() -> {
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,5);
            PathAbilityCircuits.applyPreset(player,SrpsPaths.ABUNDANCE,graph,rules);
        });
        h.runAfterDelay(100,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(player.getHealth()==9,"editing_cancels_the_old_continuation");
            h.assertTrue(player.getData(SrpsPathData.CIRCUIT_STATE).sourceReady(SrpsPaths.ABUNDANCE,0,PathRewards.time(player)),"canceled_work_does_not_lock_its_source");
            h.succeed();
        });
    }
}
