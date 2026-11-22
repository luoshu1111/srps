package net.luoshu.srps.neoforge.network;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.PlaceParticleNode;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("srps_ui")
@PrefixGameTestTemplate(false)
public final class MediaNodeGameTests {
    @GameTest(template="empty")
    public static void keyGatesMediaAndBurstBudget(GameTestHelper h) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(),"MediaTest"));
        player.setPos(h.absolutePos(net.minecraft.core.BlockPos.ZERO).getCenter());
        var path = SrpsPaths.TRAILBLAZE;
        PathRewards.unlock(player,path);
        PathData.setLevel(player,path,100);
        MainPathManager.select(player,path);
        var owned = new HashSet<String>();
        for (var kind : List.of(SrpsAbilityNodes.KEY_HELD,SrpsAbilityNodes.PLAY_MUSIC,SrpsAbilityNodes.PLACE_PARTICLE))
            owned.add(PathNodeUnlocks.plan(kind).branches().getFirst().id());
        player.setData(SrpsPathData.NODE_UNLOCKS,Set.copyOf(owned));
        var key = new PathAbilityDesign.Node("key",SrpsAbilityNodes.KEY_HELD,0,0);
        var music = new PathAbilityDesign.Node("music",SrpsAbilityNodes.PLAY_MUSIC,0,0);
        var nodes = new ArrayList<>(List.of(key,music));
        var edges = new ArrayList<>(List.of(new PathAbilityDesign.Edge("root.0","key"),new PathAbilityDesign.Edge("key","music")));
        var definition = (PlaceParticleNode)SrpsAbilityNodes.PLACE_PARTICLE.definition();
        for (int i = 0; i < 5; i++) {
            var particle = new PathAbilityDesign.Node("burst."+i,SrpsAbilityNodes.PLACE_PARTICLE,0,0);
            var original = definition.parameters(particle);
            nodes.add(definition.configure(particle,new PlaceParticleNode.Settings(original.particle(),10,150,50)));
            edges.add(new PathAbilityDesign.Edge(i == 0 ? "key" : "burst." + (i-1),particle.id()));
        }
        var rules = new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
        rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,edges),rules);
        var state = player.getData(SrpsPathData.CIRCUIT_STATE);
        long now = PathRewards.time(player);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(state.ready("music",now),"unheld_key_blocks_music");
        var held = new BitSet();
        held.set(32);
        new HeldKeysPayload(held).accept(player);
        var condition = new PathAbilityRule.Condition(key);
        h.assertTrue(condition.matches(player),"held_key_matches_interface_condition");
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(!state.ready("music",now),"key_passes_flow_to_music");
        long bursts = nodes.stream().filter(n -> n.kind()==SrpsAbilityNodes.PLACE_PARTICLE && !state.ready(n.id(),now)).count();
        h.assertTrue(bursts==4,"forty_particles_per_player_across_five_nodes");
        player.tickCount += 25;
        h.assertFalse(condition.matches(player),"missing_heartbeat_expires");
        new HeldKeysPayload(held).accept(player);
        new HeldKeysPayload(new BitSet()).accept(player);
        h.assertFalse(condition.matches(player),"release_clears_key");
        var mouse = ((net.luoshu.srps.neoforge.system.path.content.KeyHeldNode)SrpsAbilityNodes.KEY_HELD.definition()).configure(key,1);
        var rightClick = new PathAbilityRule.Condition(mouse);
        held.clear();
        held.set(1);
        new HeldKeysPayload(held).accept(player);
        h.assertTrue(rightClick.matches(player) && !condition.matches(player),"right_mouse_button_is_independent_of_keyboard");
        h.succeed();
    }
}
