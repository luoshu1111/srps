package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;

// 验证血量写入钩子、实际增量、专属归属与次生治疗隔离。
@GameTestHolder("srps_abundance")
@PrefixGameTestTemplate(false)
public final class AbundanceAbilityGameTests {
    private static ServerPlayer player(GameTestHelper h,boolean store) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"AbundanceCheck"));
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        PathRewards.unlock(player,SrpsPaths.ABUNDANCE);PathData.setLevel(player,SrpsPaths.ABUNDANCE,100);
        MainPathManager.select(player,SrpsPaths.ABUNDANCE);player.setHealth(10);
        var nodes=new ArrayList<PathAbilityDesign.Node>();
        nodes.add(new PathAbilityDesign.Node("value",EVENT_VALUE,0,0));
        nodes.add(new PathAbilityDesign.Node("ratio",RATIO,0,0,3));
        nodes.add(new PathAbilityDesign.Node("entity",OTHER,0,0));
        if(store)nodes.add(new PathAbilityDesign.Node("store",STORE,0,0,1200));
        nodes.add(new PathAbilityDesign.Node("heal",HEAL,0,0));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
        rules.set(0,new PathAbilityRule(SrpsTriggers.HEALTH_CHANGE,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.ABUNDANCE,new PathAbilityDesign.Graph(nodes,edges),rules);
        return player;
    }
    private static void near(GameTestHelper h,double actual,double expected) {
        h.assertTrue(Math.abs(actual-expected)<.0001,"Expected "+expected+", got "+actual);
    }
    @GameTest(template="empty") public static void actualHealthChanges(GameTestHelper h) {
        var player=player(h,true);var state=player.getData(SrpsPathData.CIRCUIT_STATE);
        player.setHealth(12);near(h,state.charge("store",PathRewards.time(player)),2);
        player.setHealth(11);player.setHealth(11);near(h,state.charge("store",PathRewards.time(player)),2);
        player.heal(1);near(h,state.charge("store",PathRewards.time(player)),3);
        h.succeed();
    }
    @GameTest(template="empty") public static void clampingAndFullHealth(GameTestHelper h) {
        var player=player(h,true);var state=player.getData(SrpsPathData.CIRCUIT_STATE);
        PathAbilityEffects.secondary(() -> player.setHealth(player.getMaxHealth()-1));
        player.heal(1000);near(h,state.charge("store",PathRewards.time(player)),1);
        player.heal(1000);near(h,state.charge("store",PathRewards.time(player)),1);
        h.succeed();
    }
    @GameTest(template="empty") public static void entityAndRecursion(GameTestHelper h) {
        var player=player(h,false);
        player.setHealth(12);near(h,player.getHealth(),14);
        PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);
        MainPathManager.select(player,SrpsPaths.TRAILBLAZE);
        h.runAfterDelay(21,() -> {
            player.setHealth(12);player.heal(1);near(h,player.getHealth(),14);
            h.succeed();
        });
    }
}
