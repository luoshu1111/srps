package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityPresets;
import net.luoshu.srps.neoforge.system.path.content.EntityBlockNode;
import net.luoshu.srps.neoforge.system.path.content.EntityBlockNode.Mode;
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
    @GameTest(template="empty",templateNamespace="srps_nodes") public static void entityBlockDirections(GameTestHelper h) {
        var cow=cow(h);var base=h.absolutePos(new BlockPos(3,5,3));cow.setPos(base.getX()+.5,base.getY(),base.getZ()+.5);cow.setYRot(0);cow.setXRot(0);
        h.assertTrue(EntityBlockNode.resolve(cow,Mode.BELOW).equals(base.below()),"feet_block");
        h.assertTrue(EntityBlockNode.resolve(cow,Mode.ABOVE).equals(base.above(2)),"block_above_the_full_entity_height");
        h.assertTrue(EntityBlockNode.resolve(cow,Mode.FRONT).equals(base.south()),"forward_follows_yaw");
        h.assertTrue(EntityBlockNode.resolve(cow,Mode.BACK).equals(base.north()),"back_follows_yaw");
        h.assertTrue(EntityBlockNode.resolve(cow,Mode.LEFT).equals(base.east()),"left_follows_yaw");
        h.assertTrue(EntityBlockNode.resolve(cow,Mode.RIGHT).equals(base.west()),"right_follows_yaw");
        cow.setYRot(90);h.assertTrue(EntityBlockNode.resolve(cow,Mode.FRONT).equals(base.west()),"turning_rotates_directions");cow.setYRot(0);
        cow.setYHeadRot(0);
        for(int distance=0;distance<=6;distance++)h.getLevel().setBlockAndUpdate(BlockPos.containing(cow.getEyePosition()).south(distance),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        h.assertTrue(EntityBlockNode.resolve(cow,Mode.LOOK)==null,"empty_sight_skips_target");
        var wall=BlockPos.containing(cow.getEyePosition()).south(2);h.getLevel().setBlockAndUpdate(wall,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        h.assertTrue(wall.equals(EntityBlockNode.resolve(cow,Mode.LOOK)),"sight_ray_finds_first_block");h.succeed();
    }
    @GameTest(template="empty",templateNamespace="srps_nodes") public static void entityBlocksExecuteEveryTarget(GameTestHelper h) {
        var player=player(h);var first=cow(h);var second=h.spawn(EntityType.COW,new BlockPos(4,2,3));second.setNoAi(true);
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.RANGE,0,0).withRange(new PathAbilityDesign.RangeSettings(8,false,true));
        var filter=((net.luoshu.srps.neoforge.system.path.content.EntityTypeFilterNode)SrpsAbilityNodes.ENTITY_TYPE_FILTER.definition()).configure(new PathAbilityDesign.Node("filter",SrpsAbilityNodes.ENTITY_TYPE_FILTER,0,0),1);
        var block=new PathAbilityDesign.Node("block",SrpsAbilityNodes.ENTITY_BLOCK,0,0);var harm=new PathAbilityDesign.Node("harm",SrpsAbilityNodes.HARM,0,0);
        var graph=new PathAbilityDesign.Graph(List.of(range,filter,block,harm),List.of(new PathAbilityDesign.Edge("root.0","range"),new PathAbilityDesign.Edge("range","filter"),new PathAbilityDesign.Edge("filter","block"),new PathAbilityDesign.Edge("block","harm")));
        PathAbilityCircuits.applyPreset(player,PATH,graph,java.util.Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.HIT,List.of())));
        float firstBefore=first.getHealth(),secondBefore=second.getHealth();PathAbilityExecution.trigger(player,SrpsTriggers.HIT,first,1);
        h.assertTrue(first.getHealth()<firstBefore && second.getHealth()<secondBefore,"every_entity_runs_the_same_downstream_result_despite_shared_node_cooldown");
        firstBefore=first.getHealth();secondBefore=second.getHealth();first.invulnerableTime=0;second.invulnerableTime=0;
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,first,1);
        near(h,first.getHealth(),firstBefore,"Next activation still obeys cooldown");near(h,second.getHealth(),secondBefore,"All targets obey next activation cooldown");h.succeed();
    }
    @GameTest(template="empty",templateNamespace="srps_nodes") public static void entityBlockFanoutIsBounded(GameTestHelper h) {
        var player=player(h);for(int i=0;i<12;i++)cow(h).setInvulnerable(true);
        var center=h.absolutePos(new BlockPos(3,2,3));player.setPos(center.getX()+.5,center.getY(),center.getZ()+.5);
        var kinds=List.of(SrpsAbilityNodes.RANGE,SrpsAbilityNodes.ENTITY_BLOCK,SrpsAbilityNodes.RANGE,SrpsAbilityNodes.ENTITY_BLOCK,SrpsAbilityNodes.RANGE,SrpsAbilityNodes.ENTITY_BLOCK,SrpsAbilityNodes.HARM);
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.size();i++) {nodes.add(new PathAbilityDesign.Node("bounded."+i,kinds.get(i),0,0));edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"bounded."+(i-1),"bounded."+i));}
        PathAbilityCircuits.applyPreset(player,PATH,new PathAbilityDesign.Graph(nodes,edges),java.util.Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.HIT,List.of())));
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(player.getData(SrpsPathData.CIRCUIT_STATE).status().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents status && status.getKey().equals("srps.path_ability_execution.text_4"),"Nested entity fanout stops at the execution budget: "+player.getData(SrpsPathData.CIRCUIT_STATE).status());h.succeed();
    }

    @GameTest(template="empty",templateNamespace="srps_nodes") public static void positionAndEntityTypes(GameTestHelper h) {
        var player=player(h);var cow=cow(h);
        var item=h.spawn(EntityType.ITEM,new BlockPos(3,2,3));item.setItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE));
        h.assertTrue(net.luoshu.srps.neoforge.system.path.content.EntityTypeFilterNode.matches(player,0),"player_category");
        h.assertTrue(!net.luoshu.srps.neoforge.system.path.content.EntityTypeFilterNode.matches(player,1),"mob_category_excludes_players");
        h.assertTrue(net.luoshu.srps.neoforge.system.path.content.EntityTypeFilterNode.matches(cow,1),"living_category");
        h.assertTrue(net.luoshu.srps.neoforge.system.path.content.EntityTypeFilterNode.matches(item,2),"ordinary_entity_category");
        player.setPos(cow.getX()+12,cow.getY(),cow.getZ());
        var kinds=List.of(SrpsAbilityNodes.OTHER,SrpsAbilityNodes.ENTITY_POSITION,SrpsAbilityNodes.RANGE,SrpsAbilityNodes.ENTITY_TYPE_FILTER,SrpsAbilityNodes.HARM);
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.size();i++) {
            var node=new PathAbilityDesign.Node("position."+i,kinds.get(i),0,0);
            if(i==3)node=((net.luoshu.srps.neoforge.system.path.content.EntityTypeFilterNode)kinds.get(i).definition()).configure(node,1);
            nodes.add(node);edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"position."+(i-1),node.id()));
        }
        PathAbilityCircuits.applyPreset(player,PATH,new PathAbilityDesign.Graph(nodes,edges),java.util.Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.HIT,List.of())));
        var before=cow.getHealth();PathAbilityExecution.trigger(player,SrpsTriggers.HIT,item,1);
        h.assertTrue(cow.getHealth()<before,"range_uses_ordinary_entity_position_instead_of_distant_player_position");
        h.succeed();
    }

    @GameTest(template="empty",templateNamespace="srps_nodes") public static void blockEventsProvidePosition(GameTestHelper h) {
        var player=player(h);var cow=cow(h);player.setPos(cow.getX()+12,cow.getY(),cow.getZ());
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.RANGE,0,0);
        var harm=new PathAbilityDesign.Node("harm",SrpsAbilityNodes.HARM,0,0);
        var graph=new PathAbilityDesign.Graph(List.of(range,harm),List.of(new PathAbilityDesign.Edge("root.0","range"),new PathAbilityDesign.Edge("range","harm")));
        var pos=cow.blockPosition();
        PathAbilityCircuits.applyPreset(player,PATH,graph,java.util.Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.BLOCK_BREAK,List.of())));
        var event=new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(h.getLevel(),pos,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),player);
        float before=cow.getHealth();event.setCanceled(true);
        net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents.breakBlock(event);
        near(h,cow.getHealth(),before,"Canceled break does not trigger");
        event.setCanceled(false);net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents.breakBlock(event);
        h.assertTrue(cow.getHealth()<before,"break_provides_the_block_position_to_range");
        var interacting=player(h);interacting.setPos(player.position());cow.invulnerableTime=0;
        PathAbilityCircuits.applyPreset(interacting,PATH,graph,java.util.Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT,List.of())));
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),net.minecraft.core.Direction.UP,pos,false);
        var offhand=new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(interacting,net.minecraft.world.InteractionHand.OFF_HAND,pos,hit);
        before=cow.getHealth();net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents.interactBlock(offhand);
        near(h,cow.getHealth(),before,"Offhand does not duplicate block interaction");
        var mainhand=new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(interacting,net.minecraft.world.InteractionHand.MAIN_HAND,pos,hit);
        mainhand.setCanceled(true);net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents.interactBlock(mainhand);
        near(h,cow.getHealth(),before,"Canceled interaction does not trigger");
        mainhand.setCanceled(false);net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents.interactBlock(mainhand);
        net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents.finishBlockInteractions(null);
        h.assertTrue(cow.getHealth()<before,"main_hand_interaction_supplies_block_position");
        h.succeed();
    }

    @GameTest(template="empty",templateNamespace="srps_nodes") public static void placingDoesNotInteract(GameTestHelper h) {
        var interacting=player(h);var placing=player(h);var cow=cow(h);cow.setPos(cow.getX()+1,cow.getY(),cow.getZ());
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.RANGE,0,0);
        var harm=new PathAbilityDesign.Node("harm",SrpsAbilityNodes.HARM,0,0);
        var graph=new PathAbilityDesign.Graph(List.of(range,harm),List.of(new PathAbilityDesign.Edge("root.0","range"),new PathAbilityDesign.Edge("range","harm")));
        PathAbilityCircuits.applyPreset(interacting,PATH,graph,java.util.Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT,List.of())));
        PathAbilityCircuits.applyPreset(placing,PATH,graph,java.util.Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.BLOCK_PLACE,List.of())));
        var base=h.absolutePos(new BlockPos(3,1,3));h.getLevel().setBlockAndUpdate(base,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var stack=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE,4);
        interacting.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,stack);
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(base).add(0,.5,0),net.minecraft.core.Direction.UP,base,false);
        float before=cow.getHealth();
        interacting.gameMode.useItemOn(interacting,h.getLevel(),stack,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
        h.assertTrue(h.getLevel().getBlockState(base.above()).is(net.minecraft.world.level.block.Blocks.STONE),"test_actually_placed_a_block");
        h.runAfterDelay(2,() -> {
            near(h,cow.getHealth(),before,"Actual placement must not fire interaction");
            h.getLevel().removeBlock(base.above(),false);
            var second=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE,4);placing.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,second);
            placing.gameMode.useItemOn(placing,h.getLevel(),second,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
            h.runAfterDelay(2,() -> {h.assertTrue(cow.getHealth()<before,"actual_placement_fires_the_placement_option");h.succeed();});
        });
    }

    @GameTest(template="empty") public static void actualDamageTriggersHealing(GameTestHelper h) {
        var player=player(h);var cow=cow(h);example(player,"srps.builtin_ability_presets.text_3");
        PathData.setImaginaryEnergy(player,0);
        float before=player.getHealth();
        cow.hurt(player.damageSources().playerAttack(player),1);
        double healed=player.getHealth()-before;
        h.assertTrue(healed>0 && healed<=2,"real_damage_event_did_not_execute_healing");
        near(h,PathData.getImaginaryEnergy(player),0,"Healing works without energy and does not refund it");
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,cow,10);
        near(h,player.getHealth(),before+healed,"Output cooldown must survive energy refresh");
        h.succeed();
    }

    @GameTest(template="empty") public static void countAndChargeForkRunOnce(GameTestHelper h) {
        var player=player(h);var cow=cow(h);example(player,"srps.builtin_ability_presets.text_1");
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
        var victim=player(h);var attacker=player(h);example(victim,"srps.builtin_ability_presets.text_2");example(attacker,"srps.builtin_ability_presets.text_2");
        var server=h.getLevel().getServer();boolean pvp=server.isPvpAllowed();
        try {
            server.setPvpAllowed(false);h.assertTrue(!PathAbilityExecution.canHarm(victim,attacker),"result_bypasses_pvp_rule");
            server.setPvpAllowed(true);h.assertTrue(PathAbilityExecution.canHarm(victim,attacker),"test_players_cannot_fight");
            float victimBefore=victim.getHealth(),attackerBefore=attacker.getHealth();
            victim.hurt(attacker.damageSources().playerAttack(attacker),2);
            h.assertTrue(victim.getHealth()<victimBefore,"primary_hit_failed");
            h.assertTrue(attacker.getHealth()<attackerBefore,"retaliation_did_not_hit_original_attacker");
            near(h,PathData.getImaginaryEnergy(attacker),100,"Secondary damage must not trigger another retaliation");
            near(h,PathData.getImaginaryEnergy(victim),100,"Retaliation consumes no energy");
            h.assertTrue(!PathAbilityExecution.canHarm(victim,victim),"cannot_hurt_self");
        } finally {server.setPvpAllowed(pvp);}
        h.succeed();
    }

    @GameTest(template="empty") public static void editingCatalogAndExamplesAreUsable(GameTestHelper h) {
        var player=player(h);BuiltinAbilityPresets.storeTrials(player);BuiltinAbilityPresets.storeTrials(player);
        h.assertTrue(player.getData(SrpsPathData.ABILITY_PRESETS).entries(PATH).size()==3,"example_command_duplicates_entries");
        h.assertTrue(PathAbilityCircuits.graph(player,PATH).nodes().isEmpty(),"adding_examples_overwrote_active_graph");
        PathAbilitySources.configureRule(player,PATH,0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        h.assertTrue(PathAbilitySources.rule(player,PATH,0).trigger()==SrpsTriggers.HIT,"empty_affix_slot_lost_rule");
        h.assertTrue(PathAbilityCircuits.canConnect(player,PATH,"root.0",PathAbilityDesign.Node.module("count",SrpsAbilityNodes.COUNT,0,0)),"first_counting_node_cannot_be_placed");
        h.assertTrue(PathAbilityCircuits.completion(player,PATH,"root.0").orElseThrow().stream().allMatch(n -> PathAbilityDesign.Kind.availableTypes().contains(n.kind())),"completion_offers_retired_nodes");
        var root=net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu.create(player,PATH).ui.rootElement;
        for(var kind:PathAbilityDesign.Kind.availableTypes())h.assertTrue(root.select("#graph-add-"+kind.getSerializedName()).count()==1,"Missing palette entry: "+kind);
        for(var trigger:PathAbilityRule.Trigger.availableTypes())h.assertTrue(root.select("#ability-trigger-"+trigger.getSerializedName()).count()==(trigger.available(PATH)?1:0),"Trigger catalog must follow registered ownership: "+trigger.getSerializedName());
        example(player,"srps.builtin_ability_presets.text_1");PathData.setLevel(player,PATH,20);
        float before=player.getHealth();for(int i=0;i<3;i++)PathAbilityExecution.trigger(player,SrpsTriggers.HIT,cow(h),10);
        near(h,player.getHealth(),before,"Over-budget graph executed");near(h,PathData.getImaginaryEnergy(player),100,"Over-budget graph spent energy");
        h.succeed();
    }

    @GameTest(template="empty") public static void rootsShareNumbersAndPlayersStayIsolated(GameTestHelper h) {
        var player=player(h);var other=player(h);var original=BuiltinAbilityPresets.trialPresets().get("srps.builtin_ability_presets.text_3");
        var nodes=new ArrayList<>(original.graph().nodes());var edges=new ArrayList<>(original.graph().edges());
        for(var node:original.graph().nodes())nodes.add(new PathAbilityDesign.Node("second."+node.id(),node.kind(),node.x(),node.y(),node.preset()));
        for(var edge:original.graph().edges())edges.add(new PathAbilityDesign.Edge(edge.from().equals("root.0")?"root.1":"second."+edge.from(),"second."+edge.to()));
        var rules=new ArrayList<>(original.rules());rules.set(1,rules.getFirst());
        PathAbilityCircuits.applyPreset(player,PATH,new PathAbilityDesign.Graph(nodes,edges),rules);
        float before=player.getHealth();PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,10);
        near(h,player.getHealth(),before+4,"Multiple roots retain full event value");near(h,PathData.getImaginaryEnergy(player),100,"Root results consume no energy");
        h.assertTrue(other.getData(SrpsPathData.CIRCUIT_STATE).ready("trial.3",PathRewards.time(other)),"cooldown_leaked_to_another_player");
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
        h.assertTrue(PathAbilitySources.rule(player,PATH,0).equals(rule),"source_rule_lost_on_reload");
        h.assertTrue(PathAbilitySources.rule(player,PATH,1).equals(PathAbilityRule.DEFAULT),"source_rule_leaked_into_another_interface");
        PathAbilityCircuits.save(player,PATH,BuiltinAbilityPresets.trialPresets().get("srps.builtin_ability_presets.text_3").graph());
        PathAbilitySources.resetSource(player,PATH,0);
        h.assertTrue(PathAbilitySources.rule(player,PATH,0).equals(PathAbilityRule.DEFAULT) && PathAbilityCircuits.routes(player,PATH).isEmpty(),"reset_left_source_route_active");
        var state=player.getData(SrpsPathData.CIRCUIT_STATE);long now=PathRewards.time(player);
        state.cooldown("heal",now);state.accumulate("charge",1,now);
        var tag=(net.minecraft.nbt.CompoundTag)PathAbilityCircuitState.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,state).getOrThrow();
        var restored=PathAbilityCircuitState.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,tag).getOrThrow();
        restored.clear();
        h.assertTrue(!restored.ready("heal",now),"reload_or_editing_reset_cooldown");
        h.assertTrue(restored.ready("heal",now+20),"cooldown_did_not_expire_after_one_second");
        h.assertTrue(restored.ready("other",now),"cooldown_leaked_to_another_node");
        near(h,restored.charge("charge",now),0,"Transient charge persisted");
        h.succeed();
    }
    @GameTest(template="empty") public static void healingRepeatsAfterOneSecondWithoutRollingCap(GameTestHelper h) {
        var player=player(h);example(player,"srps.builtin_ability_presets.text_3");player.setHealth(1);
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
