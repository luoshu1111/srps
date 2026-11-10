package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityPresets;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuitState;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuits;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityExecution;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySources;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

// 验证试玩节点的事件接入、分流、状态保留与服务端编辑入口。
@GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AbilityTrialGameTests {
    private static final PathType PATH=SrpsPaths.TRAILBLAZE;
    private static ServerPlayer player(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"NodeTrial")) {
            @Override public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {return getAbilities().invulnerable;}
            @Override public boolean canHarmPlayer(net.minecraft.world.entity.player.Player other) {return !isAlliedTo(other);}
        };
        try {
            var protection=ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");protection.setAccessible(true);protection.setInt(player,0);
        } catch(ReflectiveOperationException error) {throw new AssertionError(error);}
        var pos=h.absolutePos(new BlockPos(1,2,1));player.setPos(pos.getX(),pos.getY(),pos.getZ());
        PathRewards.unlock(player,PATH);PathData.setLevel(player,PATH,100);MainPathManager.select(player,PATH);
        PathData.setImaginaryEnergy(player,100);player.setHealth(player.getMaxHealth()-8);return player;
    }
    private static Cow cow(GameTestHelper h) {
        var cow=h.spawn(EntityType.COW,new BlockPos(3,2,3));cow.setNoAi(true);return cow;
    }
    private static void example(ServerPlayer player,String name) {
        var snapshot=BuiltinAbilityPresets.trialPresets().get(name);
        PathAbilityCircuits.applyPreset(player,PATH,snapshot.graph(),snapshot.rules());
    }
    private static void near(GameTestHelper h,double actual,double expected,String message) {
        h.assertTrue(Math.abs(actual-expected)<.0001,message+": "+actual+" != "+expected);
    }

    @GameTest(template="empty") public static void actualDamageTriggersHealing(GameTestHelper h) {
        var player=player(h);var cow=cow(h);example(player,"试用_吸血");
        PathData.setImaginaryEnergy(player,0);
        float before=player.getHealth();
        cow.hurt(player.damageSources().playerAttack(player),1);
        double healed=player.getHealth()-before;
        h.assertTrue(healed>0 && healed<=2,"Real damage event did not execute healing");
        near(h,PathData.getImaginaryEnergy(player),0,"Healing works without energy and does not refund it");
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,cow,10);
        near(h,player.getHealth(),before+healed,"Output cooldown must survive energy refresh");
        h.succeed();
    }

    @GameTest(template="empty") public static void countAndChargeForkRunOnce(GameTestHelper h) {
        var player=player(h);var cow=cow(h);example(player,"试用_蓄力分流");
        float health=player.getHealth(),target=cow.getHealth();
        for(int i=0;i<2;i++) {
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,cow,10);PathAbilitySources.refresh(player);
            near(h,player.getHealth(),health,"Shared prefix counted more than once");
        }
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,cow,10);
        near(h,player.getHealth(),health+2,"Heal branch receives full value");
        near(h,cow.getHealth(),target-2,"Damage branch receives full value");
        near(h,PathData.getImaginaryEnergy(player),100,"Neither branch consumes energy");
        near(h,player.getData(SrpsPathData.CIRCUIT_STATE).charge("trial.3",PathRewards.time(player)),0,"Actual effects consume shared charge once");
        h.succeed();
    }

    @GameTest(template="empty") public static void chargeSurvivesRefreshAndFailedOutput(GameTestHelper h) {
        var player=player(h);var kinds=List.of(SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.STORE,SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL);
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.size();i++) {nodes.add(PathAbilityDesign.Node.module("n"+i,kinds.get(i),0,0));edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"n"+(i-1),"n"+i));}
        PathAbilitySources.configureRule(player,PATH,0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.save(player,PATH,new PathAbilityDesign.Graph(nodes,edges));player.setHealth(player.getMaxHealth());
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,5);
        PathAbilitySources.refresh(player);near(h,player.getData(SrpsPathData.CIRCUIT_STATE).charge("n2",PathRewards.time(player)),1,"Partial charge survives refresh");
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,5);
        near(h,PathData.getImaginaryEnergy(player),100,"Full health consumes no energy");
        near(h,player.getData(SrpsPathData.CIRCUIT_STATE).charge("n2",PathRewards.time(player)),2,"Failed output retains charge");
        player.setHealth(player.getMaxHealth()-3);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        near(h,player.getHealth(),player.getMaxHealth()-.8,"Stored overflow is released");
        PathAbilityCircuits.configurePreset(player,PATH,"n2",nodes.get(2).withPreset(1));
        near(h,player.getData(SrpsPathData.CIRCUIT_STATE).charge("n2",PathRewards.time(player)),0,"Editing clears node state");
        h.succeed();
    }

    @GameTest(template="empty") public static void realRetaliationDoesNotRecurse(GameTestHelper h) {
        var victim=player(h);var attacker=player(h);example(victim,"试用_反击");example(attacker,"试用_反击");
        var server=h.getLevel().getServer();boolean pvp=server.isPvpAllowed();
        try {
            server.setPvpAllowed(false);h.assertTrue(!PathAbilityExecution.canHarm(victim,attacker),"Result bypasses PVP rule");
            server.setPvpAllowed(true);h.assertTrue(PathAbilityExecution.canHarm(victim,attacker),"Test players cannot fight");
            float victimBefore=victim.getHealth(),attackerBefore=attacker.getHealth();
            victim.hurt(attacker.damageSources().playerAttack(attacker),2);
            h.assertTrue(victim.getHealth()<victimBefore,"Primary hit failed");
            h.assertTrue(attacker.getHealth()<attackerBefore,"Retaliation did not hit original attacker");
            near(h,PathData.getImaginaryEnergy(attacker),100,"Secondary damage must not trigger another retaliation");
            near(h,PathData.getImaginaryEnergy(victim),100,"Retaliation consumes no energy");
            h.assertTrue(!PathAbilityExecution.canHarm(victim,victim),"Cannot hurt self");
        } finally {server.setPvpAllowed(pvp);}
        h.succeed();
    }

    @GameTest(template="empty") public static void editingCatalogAndExamplesAreUsable(GameTestHelper h) {
        var player=player(h);BuiltinAbilityPresets.storeTrials(player);BuiltinAbilityPresets.storeTrials(player);
        h.assertTrue(player.getData(SrpsPathData.ABILITY_PRESETS).entries(PATH).size()==3,"Example command duplicates entries");
        h.assertTrue(PathAbilityCircuits.graph(player,PATH).nodes().isEmpty(),"Adding examples overwrote active graph");
        PathAbilitySources.configureRule(player,PATH,0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        h.assertTrue(PathAbilitySources.rule(player,PATH,0).trigger()==SrpsTriggers.HIT,"Empty affix slot lost rule");
        h.assertTrue(PathAbilityCircuits.canConnect(player,PATH,"root.0",PathAbilityDesign.Node.module("count",SrpsAbilityNodes.COUNT,0,0)),"First counting node cannot be placed");
        h.assertTrue(PathAbilityCircuits.completion(player,PATH,"root.0").orElseThrow().stream().allMatch(n -> PathAbilityDesign.Kind.availableTypes().contains(n.kind())),"Completion offers retired nodes");
        var root=net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu.create(player,PATH).ui.rootElement;
        for(var kind:PathAbilityDesign.Kind.availableTypes())h.assertTrue(root.select("#graph-add-"+kind.getSerializedName()).count()==1,"Missing palette entry: "+kind);
        for(var trigger:PathAbilityRule.Trigger.availableTypes())h.assertTrue(root.select("#ability-trigger-"+trigger.getSerializedName()).count()==(trigger.available(PATH)?1:0),"Trigger catalog must follow registered ownership: "+trigger.getSerializedName());
        example(player,"试用_蓄力分流");PathData.setLevel(player,PATH,20);
        float before=player.getHealth();for(int i=0;i<3;i++)PathAbilityExecution.trigger(player,SrpsTriggers.HIT,cow(h),10);
        near(h,player.getHealth(),before,"Over-budget graph executed");near(h,PathData.getImaginaryEnergy(player),100,"Over-budget graph spent energy");
        h.succeed();
    }

    @GameTest(template="empty") public static void rootsShareNumbersAndPlayersStayIsolated(GameTestHelper h) {
        var player=player(h);var other=player(h);var original=BuiltinAbilityPresets.trialPresets().get("试用_吸血");
        var nodes=new ArrayList<>(original.graph().nodes());var edges=new ArrayList<>(original.graph().edges());
        for(var node:original.graph().nodes())nodes.add(new PathAbilityDesign.Node("second."+node.id(),node.kind(),node.x(),node.y(),node.preset()));
        for(var edge:original.graph().edges())edges.add(new PathAbilityDesign.Edge(edge.from().equals("root.0")?"root.1":"second."+edge.from(),"second."+edge.to()));
        var rules=new ArrayList<>(original.rules());rules.set(1,rules.getFirst());
        PathAbilityCircuits.applyPreset(player,PATH,new PathAbilityDesign.Graph(nodes,edges),rules);
        float before=player.getHealth();PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,10);
        near(h,player.getHealth(),before+4,"Multiple roots retain full event value");near(h,PathData.getImaginaryEnergy(player),100,"Root results consume no energy");
        h.assertTrue(other.getData(SrpsPathData.CIRCUIT_STATE).ready("trial.3",PathRewards.time(other)),"Cooldown leaked to another player");
        h.succeed();
    }

    @GameTest(template="empty") public static void sourceConfigAndBudgetsSurviveReload(GameTestHelper h) {
        var player=player(h);
        var rule=new PathAbilityRule(SrpsTriggers.HIT,List.of());
        PathAbilitySources.configureRule(player,PATH,0,rule);
        var sources=player.getData(SrpsPathData.ABILITY_SOURCES);
        var codec=net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySourceConfig.CODEC;
        var restoredSources=codec.parse(net.minecraft.nbt.NbtOps.INSTANCE,codec.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,sources).getOrThrow()).getOrThrow();
        player.setData(SrpsPathData.ABILITY_SOURCES,restoredSources);
        h.assertTrue(PathAbilitySources.rule(player,PATH,0).equals(rule),"Source rule lost on reload");
        h.assertTrue(PathAbilitySources.rule(player,PATH,1).equals(PathAbilityRule.DEFAULT),"Source rule leaked into another interface");
        PathAbilityCircuits.save(player,PATH,BuiltinAbilityPresets.trialPresets().get("试用_吸血").graph());
        PathAbilitySources.resetSource(player,PATH,0);
        h.assertTrue(PathAbilitySources.rule(player,PATH,0).equals(PathAbilityRule.DEFAULT) && PathAbilityCircuits.routes(player,PATH).isEmpty(),"Reset left source route active");
        var state=player.getData(SrpsPathData.CIRCUIT_STATE);long now=PathRewards.time(player);
        state.cooldown("heal",now);state.accumulate("charge",1,now);
        var tag=(net.minecraft.nbt.CompoundTag)PathAbilityCircuitState.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,state).getOrThrow();
        var restored=PathAbilityCircuitState.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,tag).getOrThrow();
        restored.clear();
        h.assertTrue(!restored.ready("heal",now),"Reload or editing reset cooldown");
        h.assertTrue(restored.ready("heal",now+20),"Cooldown did not expire after one second");
        h.assertTrue(restored.ready("other",now),"Cooldown leaked to another node");
        near(h,restored.charge("charge",now),0,"Transient charge persisted");
        h.succeed();
    }
    @GameTest(template="empty") public static void healingRepeatsAfterOneSecondWithoutRollingCap(GameTestHelper h) {
        var player=player(h);example(player,"试用_吸血");player.setHealth(1);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,50);
        near(h,player.getHealth(),11,"Healing must exceed old per-hit and five-second caps");
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,50);
        near(h,player.getHealth(),11,"Same node must cool down");
        h.runAtTickTime(20,() -> {
            player.setHealth(1);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,50);
            near(h,player.getHealth(),11,"One-second cooldown must expire without shared output/receive cap");h.succeed();
        });
    }
}
