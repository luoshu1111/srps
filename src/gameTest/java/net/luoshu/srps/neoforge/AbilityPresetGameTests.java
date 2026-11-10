package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuits;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySources;
import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

// 验证预设持久化、分享码格式、切换规则与失败时的状态隔离。
@GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AbilityPresetGameTests {
    private static final PathType PATH=SrpsPaths.TRAILBLAZE;
    private static ServerPlayer player(GameTestHelper h) {
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"PresetTest"));
        PathRewards.unlock(p,PATH);PathData.setLevel(p,PATH,100);return p;
    }
    private static void rule(ServerPlayer p,PathAbilityRule.Trigger<?> trigger) {PathAbilitySources.configureRule(p,PATH,0,new PathAbilityRule(trigger,List.of()));}
    private static PathAbilityDesign.Graph chain(PathAbilityDesign.Kind... kinds) {
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();String previous="root.0";
        for(int i=0;i<kinds.length;i++) {
            var node=PathAbilityDesign.Node.module("n"+i,kinds[i],240+i*90,240);
            nodes.add(node);edges.add(new PathAbilityDesign.Edge(previous,node.id()));previous=node.id();
        }
        return new PathAbilityDesign.Graph(nodes,edges);
    }
    @GameTest(template="empty") public static void namedPresetsRoundTripAndRejectInvalidRules(GameTestHelper h) {
        var p=player(h);rule(p,SrpsTriggers.HIT);
        var original=chain(SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL);
        var graph=new PathAbilityDesign.Graph(original.nodes().stream().map(n -> n.kind()==SrpsAbilityNodes.RATIO?n.withPreset(2):n).toList(),original.edges());
        PathAbilityCircuits.save(p,PATH,graph);
        var snapshot=PathAbilityPresets.capture(p,PATH);PathAbilityPresets.store(p,PATH,"测试1",snapshot);
        var code=PathAbilityPresets.share(PATH,snapshot);
        h.assertTrue(PathAbilityPresets.unshare(PATH,"  "+code+"\n").equals(snapshot),"Share code did not round trip");
        for(var invalid:List.of("", "SRPS1:invalid", "SRPS2:broken", code.substring(0,code.length()/2), "SRPS2:"+"a".repeat(45000))) {
            boolean failed=false;try {PathAbilityPresets.unshare(PATH,invalid);}catch(IllegalArgumentException expected) {failed=true;}
            h.assertTrue(failed,"Invalid share code was accepted");
        }
        boolean wrongPath=false;
        try {PathAbilityPresets.unshare(PathType.values()[1],code);}catch(IllegalArgumentException expected) {wrongPath=true;}
        h.assertTrue(wrongPath,"Share code crossed paths");
        var saved=p.getData(SrpsPathData.ABILITY_PRESETS);
        var nbt=PathAbilityPresets.CODEC.encodeStart(NbtOps.INSTANCE,saved).getOrThrow();
        h.assertTrue(PathAbilityPresets.CODEC.parse(NbtOps.INSTANCE,nbt).getOrThrow().equals(saved),"Preset attachment did not round trip");
        var data=new PathAbilityPresets.ShareData(2,PATH,snapshot);
        var json=PathAbilityPresets.ShareData.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,data).getOrThrow();
        h.assertTrue(PathAbilityPresets.ShareData.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,json).getOrThrow().equals(data),"JSON preset did not round trip");
        PathAbilityCircuits.save(p,PATH,PathAbilityDesign.Graph.EMPTY);rule(p,SrpsTriggers.NONE);
        PathAbilityPresets.apply(p,PATH,"测试1");
        h.assertTrue(PathAbilityCircuits.graph(p,PATH).equals(graph),"Preset graph was not restored");
        h.assertTrue(PathAbilitySources.rule(p,PATH,0).trigger()==SrpsTriggers.HIT,"Preset source rule was not restored");
        var locked=new PathAbilityPresets.Snapshot(graph,Collections.nCopies(5,PathAbilityRule.DEFAULT));
        PathAbilityPresets.store(p,PATH,"未配置",locked);
        var before=p.getData(SrpsPathData.ABILITY_SOURCES);
        boolean rejected=false;try {PathAbilityPresets.apply(p,PATH,"未配置");}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathAbilityCircuits.graph(p,PATH).equals(graph) && p.getData(SrpsPathData.ABILITY_SOURCES).equals(before),"Rejected preset changed live state");
        rejected=false;try {PathAbilityPresets.store(p,PATH,"测试1",locked);}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathAbilityPresets.get(p,PATH,"测试1").equals(snapshot),"Duplicate name overwrote saved preset");
        PathAbilityPresets.delete(p,PATH,"测试1");
        h.assertTrue(!p.getData(SrpsPathData.ABILITY_PRESETS).entries(PATH).containsKey("测试1"),"Preset deletion failed");
        rejected=false;try {PathAbilityPresets.name("../escape");}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected,"Preset name allowed a path traversal");
        System.out.println("Ability preset persistence passed: NBT, JSON, node parameters, rules, invalid source rules and duplicate protection.");h.succeed();
    }
    @GameTest(template="empty") public static void presetsStayIsolatedAndEnforceCapacity(GameTestHelper h) {
        var p=player(h);var other=player(h);var snapshot=PathAbilityPresets.capture(p,PATH);
        for(int i=0;i<16;i++)PathAbilityPresets.store(p,PATH,"preset_"+i,snapshot);
        var before=p.getData(SrpsPathData.ABILITY_PRESETS);
        boolean rejected=false;try {PathAbilityPresets.store(p,PATH,"overflow",snapshot);}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && p.getData(SrpsPathData.ABILITY_PRESETS).equals(before),"Preset capacity failure changed stored data");
        h.assertTrue(other.getData(SrpsPathData.ABILITY_PRESETS).equals(PathAbilityPresets.EMPTY),"Presets leaked between players");
        h.assertTrue(before.paths().keySet().equals(Set.of(PATH)),"Presets leaked between paths");
        PathAbilityPresets.delete(p,PATH,"preset_0");PathAbilityPresets.store(p,PATH,"replacement",snapshot);
        h.assertTrue(p.getData(SrpsPathData.ABILITY_PRESETS).entries(PATH).size()==16,"Deleted preset did not release capacity");
        var data=new PathAbilityPresets.ShareData(2,PATH,snapshot);
        var json=PathAbilityPresets.ShareData.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,data).getOrThrow().getAsJsonObject();
        json.addProperty("version",3);
        h.assertTrue(PathAbilityPresets.ShareData.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,json).error().isPresent(),"Unknown file version was accepted");
        System.out.println("Ability preset isolation passed: player/path isolation, capacity and file version checks.");h.succeed();
    }
}
