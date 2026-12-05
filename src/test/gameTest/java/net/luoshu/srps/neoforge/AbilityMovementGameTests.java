package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.network.PathMovementSync;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.system.path.content.CollisionNode;
import net.luoshu.srps.neoforge.system.path.content.ExplosionNode;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.registry.*;
import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.*;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.network.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;

@GameTestHolder("srps_movement")
@PrefixGameTestTemplate(false)
public final class AbilityMovementGameTests {
    private static ServerPlayer player(GameTestHelper h) {
        return prepare(h,new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"MovementCheck")));
    }
    private static ServerPlayer prepare(GameTestHelper h,ServerPlayer player) {
        var pos=h.absolutePos(new BlockPos(1,3,1));player.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);
        MainPathManager.select(player,SrpsPaths.TRAILBLAZE);PathData.setImaginaryEnergy(player,100);
        player.setData(SrpsPathData.NODE_UNLOCKS,PathNodeUnlocks.plans().stream().flatMap(plan -> plan.branches().stream())
            .map(PathNodeUnlocks.Branch::id).collect(java.util.stream.Collectors.toUnmodifiableSet()));
        player.setHealth(player.getMaxHealth()-4);return player;
    }
    private static PathAbilityDesign.Node node(PathAbilityDesign.Kind kind,int preset) {
        return new PathAbilityDesign.Node(kind.getSerializedName(),kind,0,0,preset);
    }
    private static void graph(ServerPlayer player,PathAbilityDesign.Node... nodes) {
        graph(player,SrpsTriggers.MOVE,nodes);
    }
    private static void graph(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,PathAbilityDesign.Node... nodes) {
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.length;i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes[i-1].id(),nodes[i].id()));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(trigger,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,new PathAbilityDesign.Graph(List.of(nodes),edges),rules);
    }
    private static void flush(ServerPlayer player) {PathAbilityMovement.tick(new PlayerTickEvent.Post(player));}
    static List<Packet<?>> connection(GameTestHelper h,ServerPlayer player) {
        var sent=new ArrayList<Packet<?>>();
        player.connection=new ServerGamePacketListenerImpl(h.getLevel().getServer(),
            new Connection(PacketFlow.SERVERBOUND),player,
            CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(Packet<?> packet) {sent.add(packet);}
        };
        return sent;
    }
    private static void near(GameTestHelper h,double actual,double expected,String message) {
        h.assertTrue(Math.abs(actual-expected)<.0001,message+": "+actual+" != "+expected);
    }
    @GameTest(template="empty") public static void sharedJudgmentsMatchInNodesAndFreeSlots(GameTestHelper h) {
        for(var kind:PathAbilityRule.Condition.availableTypes())for(int preset=0;preset<2;preset++)
            for(boolean active:List.of(false,true))for(boolean slot:List.of(false,true)) {
                var player=player(h);var condition=new PathAbilityRule.Condition(kind,preset);var heal=node(HEAL,0);
                if(slot) {
                    graph(player,SrpsTriggers.HIT,heal);
                    PathAbilitySources.configureRule(player,SrpsPaths.TRAILBLAZE,0,new PathAbilityRule(SrpsTriggers.HIT,List.of(condition)));
                } else graph(player,SrpsTriggers.HIT,condition.node(),heal);
                if(kind==SNEAKING)player.setShiftKeyDown(active);
                if(kind==SPRINTING)player.setSprinting(active);
                if(kind==JUMPING) {
                    player.setOnGround(true);
                    if(active)player.jumpFromGround();
                    player.setOnGround(false);player.setDeltaMovement(0,.42,0);
                }
                float before=player.getHealth();
                PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
                near(h,player.getHealth(),before+(condition.matches(active)?1:0),"Same judgment in node and condition slot: "+kind+"/"+preset+"/"+slot);
                near(h,PathInterfaceGrowth.capacity(player,SrpsPaths.TRAILBLAZE,0)-PathAbilityCircuits.remaining(player,SrpsPaths.TRAILBLAZE,"root.0"),
                    heal.cost(SrpsPaths.TRAILBLAZE)+(slot?0:condition.node().cost(SrpsPaths.TRAILBLAZE)),"Only graph judgments use fees");
                PathAbilityMovement.clear(player);
            }
        h.succeed();
    }
    @GameTest(template="empty") public static void jumpJudgmentClearsOnLandingAndTeleport(GameTestHelper h) {
        var player=player(h);player.setOnGround(false);player.setDeltaMovement(0,-.2,0);
        h.assertTrue(!PathAbilityMovement.jumping(player),"falling_does_not_start_a_jump");
        player.setOnGround(true);player.jumpFromGround();player.setOnGround(false);
        h.assertTrue(PathAbilityMovement.jumping(player),"actual_jump_event_starts_the_judgment");
        player.setDeltaMovement(0,-.2,0);
        h.assertTrue(PathAbilityMovement.jumping(player),"the_descending_part_of_a_jump_remains_active");
        h.runAfterDelay(1,() -> {
            player.setOnGround(true);
            h.assertTrue(!PathAbilityMovement.jumping(player),"landing_ends_the_judgment");
            player.jumpFromGround();player.setOnGround(false);connection(h,player);
            player.connection.teleport(player.getX()+2,player.getY(),player.getZ(),0,0);
            h.assertTrue(!PathAbilityMovement.jumping(player),"teleport_clears_jump_state");
            PathAbilityMovement.clear(player);h.succeed();
        });
    }
    @GameTest(template="empty") public static void firstJudgmentBecomesInterfaceCondition(GameTestHelper h) {
        var player=player(h);graph(player,SrpsTriggers.MOVE);
        var judgment=node(SPRINTING,1);var before=PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE);
        double budget=PathAbilityCircuits.remaining(player,SrpsPaths.TRAILBLAZE,"root.0");
        h.assertTrue(PathAbilityCircuits.canConnect(player,SrpsPaths.TRAILBLAZE,"root.0",judgment),"first_judgment_is_selectable");
        PathAbilityEditHistory.begin(player,SrpsPaths.TRAILBLAZE);
        PathAbilityEditHistory.edit(player,SrpsPaths.TRAILBLAZE,() -> PathAbilityCircuits.place(player,SrpsPaths.TRAILBLAZE,"root.0",judgment));
        var installed=PathAbilitySources.rule(player,SrpsPaths.TRAILBLAZE,0);
        h.assertTrue(installed.modifiers().equals(List.of(new PathAbilityRule.Condition(SPRINTING,1))),"first_judgment_keeps_its_parameters_in_the_condition_slot");
        h.assertTrue(PathAbilityCircuits.graph(player,SrpsPaths.TRAILBLAZE).equals(before.graph()),"automatic_condition_leaves_no_graph_node_or_edge");
        near(h,PathAbilityCircuits.remaining(player,SrpsPaths.TRAILBLAZE,"root.0"),budget,"Automatic condition is free");
        PathAbilityEditHistory.restore(player,SrpsPaths.TRAILBLAZE,false);
        h.assertTrue(PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).equals(before),"undo_restores_the_source_and_graph_together");
        PathAbilityEditHistory.restore(player,SrpsPaths.TRAILBLAZE,true);
        h.assertTrue(PathAbilitySources.rule(player,SrpsPaths.TRAILBLAZE,0).equals(installed),"redo_restores_the_condition");
        PathAbilityCircuits.place(player,SrpsPaths.TRAILBLAZE,"root.0",judgment.withPreset(0));
        h.assertTrue(PathAbilitySources.rule(player,SrpsPaths.TRAILBLAZE,0).modifiers().equals(List.of(new PathAbilityRule.Condition(SPRINTING))),"selecting_the_same_judgment_updates_it_without_duplicating_slots");
        graph(player,SrpsTriggers.MOVE,node(CONSTANT,0),node(HEAL,0));
        PathAbilityCircuits.place(player,SrpsPaths.TRAILBLAZE,"constant",judgment);
        h.assertTrue(PathAbilityCircuits.graph(player,SrpsPaths.TRAILBLAZE).nodes().contains(judgment),"a_downstream_judgment_remains_a_graph_node");
        h.assertTrue(PathAbilitySources.rule(player,SrpsPaths.TRAILBLAZE,0).modifiers().isEmpty(),"a_downstream_judgment_does_not_change_source_conditions");
        var snapshot=PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE);
        h.assertTrue(!PathAbilityCircuits.canConnect(player,SrpsPaths.TRAILBLAZE,"root.1",node(JUMPING,0)),"missing_trigger_blocks_automatic_installation");
        boolean rejected=false;
        try {PathAbilityCircuits.place(player,SrpsPaths.TRAILBLAZE,"root.1",node(JUMPING,0));}
        catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).equals(snapshot),"rejected_installation_leaves_graph_and_rules_unchanged");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void connectedJudgmentMovesIntoInterfaceAtomically(GameTestHelper h) {
        var player=player(h);var judgment=node(JUMPING,0);var heal=node(HEAL,0);
        graph(player,judgment,heal);var before=PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE);
        double remaining=PathAbilityCircuits.remaining(player,SrpsPaths.TRAILBLAZE,"root.0");
        h.assertTrue(PathAbilityCircuits.canConnect(player,SrpsPaths.TRAILBLAZE,"root.0",judgment),"existing_first_judgment_can_move_into_its_interface");
        PathAbilityEditHistory.begin(player,SrpsPaths.TRAILBLAZE);
        PathAbilityEditHistory.edit(player,SrpsPaths.TRAILBLAZE,() -> PathAbilityCircuits.connectConfigured(player,SrpsPaths.TRAILBLAZE,"root.0",judgment.id(),judgment.withPreset(1)));
        var installed=PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE);
        h.assertTrue(installed.graph().nodes().equals(List.of(heal)) && installed.graph().edges().equals(List.of(new PathAbilityDesign.Edge("root.0",heal.id()))),"moving_judgment_removes_it_and_reconnects_its_downstream_node");
        h.assertTrue(installed.rules().getFirst().modifiers().equals(List.of(new PathAbilityRule.Condition(JUMPING,1))),"reconnect_keeps_confirmed_parameters");
        near(h,PathAbilityCircuits.remaining(player,SrpsPaths.TRAILBLAZE,"root.0"),remaining+judgment.cost(SrpsPaths.TRAILBLAZE),"Removed graph judgment releases its fee");
        PathAbilityEditHistory.restore(player,SrpsPaths.TRAILBLAZE,false);
        h.assertTrue(PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).equals(before),"undo_restores_node_edges_and_conditions_together");
        PathAbilityEditHistory.restore(player,SrpsPaths.TRAILBLAZE,true);
        h.assertTrue(PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).equals(installed),"redo_restores_the_entire_conversion");
        graph(player,judgment,heal);
        var rules=new ArrayList<>(PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).rules());rules.set(1,new PathAbilityRule(SrpsTriggers.MOVE,List.of()));
        var a=heal.relocated("a",0,0);var b=heal.relocated("b",0,0);
        var full=new PathAbilityDesign.Graph(List.of(judgment,heal,a,b),List.of(new PathAbilityDesign.Edge("root.0",judgment.id()),
            new PathAbilityDesign.Edge(judgment.id(),heal.id()),new PathAbilityDesign.Edge("root.1",a.id()),new PathAbilityDesign.Edge("root.1",b.id())));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,full,rules);
        var snapshot=PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE);
        h.assertTrue(!PathAbilityCircuits.canConnect(player,SrpsPaths.TRAILBLAZE,"root.1",judgment),"downstream_edges_cannot_overflow_interface_fanout");
        boolean rejected=false;
        try {PathAbilityCircuits.connect(player,SrpsPaths.TRAILBLAZE,"root.1",judgment.id());}
        catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).equals(snapshot),"invalid_conversion_does_not_partially_remove_a_node_or_install_a_condition");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void actionDefaultsAndOverrides(GameTestHelper h) {
        var player=player(h);float health=player.getHealth();graph(player,node(HEAL,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        near(h,player.getHealth(),health+1,"Healing defaults to self and one health");PathAbilityMovement.clear(player);
        var attacker=player(h);var target=h.spawn(EntityType.COW,new BlockPos(3,3,1));health=target.getHealth();
        graph(attacker,SrpsTriggers.HIT,node(HARM,0));
        PathAbilityExecution.trigger(attacker,SrpsTriggers.HIT,target,7);
        near(h,target.getHealth(),health-1,"Harm defaults to event opponent and one damage");PathAbilityMovement.clear(attacker);
        var healer=player(h);target.setHealth(target.getMaxHealth()-6);health=target.getHealth();float ownHealth=healer.getHealth();
        graph(healer,SrpsTriggers.HIT,node(EVENT_VALUE,0),node(OTHER,0),node(HEAL,0).withActionTier(10));
        PathAbilityExecution.trigger(healer,SrpsTriggers.HIT,target,2);
        near(h,target.getHealth(),health+4,"Explicit target and raw number override both defaults before strength");
        near(h,healer.getHealth(),ownHealth,"Explicit target does not fall back to self");PathAbilityMovement.clear(healer);
        var zero=player(h);health=zero.getHealth();
        graph(zero,node(CONSTANT,0),node(RATIO,1000),node(HEAL,0));zero.setKnownMovement(new Vec3(.1,0,0));flush(zero);
        near(h,zero.getHealth(),health,"Explicit zero does not fall back to default one");PathAbilityMovement.clear(zero);h.succeed();
    }
    @GameTest(template="empty") public static void motionAndSupportDefaultInputs(GameTestHelper h) {
        for(boolean override:List.of(false,true)) {
            var player=player(h);var sent=connection(h,player);var nodes=new ArrayList<PathAbilityDesign.Node>();
            if(override)nodes.add(node(CONSTANT,0));
            nodes.add(node(DIRECTION,3));nodes.add(node(MOTION,0).withActionTier(10));
            graph(player,nodes.toArray(PathAbilityDesign.Node[]::new));sent.clear();player.setKnownMovement(new Vec3(.1,0,0));flush(player);
            var impulse=sent.stream().filter(packet -> packet instanceof ClientboundCustomPayloadPacket custom
                && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((ClientboundCustomPayloadPacket)packet).payload()).findFirst().orElseThrow();
            near(h,impulse.y(),override?1:.1,"Motion uses the move trigger speed or the explicit number");PathAbilityMovement.clear(player);
            var supported=player(h);var packets=connection(h,supported);
            if(override)graph(supported,node(CONSTANT,0),node(SUPPORT,0).withActionTier(10));
            else graph(supported,node(SUPPORT,0).withActionTier(10));
            packets.clear();supported.setKnownMovement(new Vec3(.1,0,0));flush(supported);
            var support=packets.stream().filter(packet -> packet instanceof ClientboundCustomPayloadPacket custom
                && custom.payload() instanceof PathMovementSync).map(packet -> (PathMovementSync)((ClientboundCustomPayloadPacket)packet).payload()).findFirst().orElseThrow();
            near(h,support.ticks(),override?40:4,"Support scales the trigger value or explicit seconds");PathAbilityMovement.clear(supported);
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void physicalMovementIsMergedAndPositionsDoNotTrigger(GameTestHelper h) {
        var player=player(h);graph(player,node(READ,0),node(RATIO,0),node(SELF,0),node(HEAL,0));
        float health=player.getHealth();player.setPos(player.getX()+.1,player.getY(),player.getZ());flush(player);
        near(h,player.getHealth(),health,"setPos is not physical movement");
        player.move(MoverType.SELF,new Vec3(.2,0,0));player.move(MoverType.PISTON,new Vec3(.3,0,0));flush(player);
        near(h,player.getHealth(),health+.1,"Both actual moves combine into one event");
        near(h,PathData.getImaginaryEnergy(player),100,"Merged event consumes no energy");
        player.getData(SrpsPathData.CIRCUIT_STATE).status("sentinel");flush(player);
        h.assertTrue(player.getData(SrpsPathData.CIRCUIT_STATE).status().equals("sentinel"),"no_stale_movement_retrigger");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void blockedMovementAndTeleportAreIgnored(GameTestHelper h) {
        var player=player(h);graph(player,node(SELF,0),node(SUPPORT,0));
        var wall=h.absolutePos(new BlockPos(2,3,1));h.getLevel().setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        player.setPos(wall.getX()-player.getBbWidth()/2.0,wall.getY(),wall.getZ()+.5);
        player.getData(SrpsPathData.CIRCUIT_STATE).status("sentinel");
        player.move(MoverType.SELF,new Vec3(.5,0,0));flush(player);
        h.assertTrue(player.getData(SrpsPathData.CIRCUIT_STATE).status().equals("sentinel"),"fully_blocked_motion_must_not_trigger");
        connection(h,player);
        player.setKnownMovement(new Vec3(.1,0,0));
        player.connection.teleport(player.getX(),player.getY()+2,player.getZ(),0,0,Set.of());flush(player);
        near(h,PathData.getImaginaryEnergy(player),100,"Teleport clears pending movement");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void acceptedPacketsTriggerAndRejectedPacketsDoNot(GameTestHelper h) {
        var player=player(h);graph(player,node(READ,0),node(RATIO,0),node(SELF,0),node(HEAL,0));connection(h,player);h.getLevel().addNewPlayer(player);
        float before=player.getHealth();
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(player.getX()+.3,player.getY(),player.getZ(),false));
        flush(player);near(h,player.getHealth(),before+.06,"Accepted network movement must trigger exactly once");
        player.getData(SrpsPathData.CIRCUIT_STATE).status("sentinel");
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(player.getX()+1000,player.getY(),player.getZ(),false));
        flush(player);h.assertTrue(player.getData(SrpsPathData.CIRCUIT_STATE).status().equals("sentinel"),"rejected_movement_must_not_trigger");
        PathAbilityMovement.clear(player);h.getLevel().removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);h.succeed();
    }
    @GameTest(template="empty") public static void serverVehicleMovementIncludesPassengers(GameTestHelper h) {
        var player=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"MovementRider"),ClientInformation.createDefault());
        connection(h,player);prepare(h,player);h.getLevel().addNewPlayer(player);
        var boat=h.spawn(EntityType.BOAT,new BlockPos(1,3,1));
        h.assertTrue(player.startRiding(boat,true),"test_rider_must_mount");
        graph(player,node(READ,0),node(RATIO,0),node(SELF,0),node(HEAL,0));float before=player.getHealth();
        boat.move(MoverType.SELF,new Vec3(.4,0,0));flush(player);
        near(h,player.getHealth(),before+.08,"Vehicle physical movement must reach rider trigger");
        player.stopRiding();PathAbilityMovement.clear(player);h.getLevel().removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);h.succeed();
    }
    @GameTest(template="empty") public static void movementWithoutEnergyHasNoSpeedCap(GameTestHelper h) {
        var player=player(h);graph(player,node(CONSTANT,2),node(RATIO,3),node(DIRECTION,3),node(SELF,0),node(MOTION,0).withActionTier(10));
        var sent=connection(h,player);
        PathData.setImaginaryEnergy(player,0);player.setDeltaMovement(Vec3.ZERO);
        player.setKnownMovement(new Vec3(0,1.99,0));flush(player);
        var impulses=sent.stream().filter(packet -> packet instanceof ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((ClientboundCustomPayloadPacket)packet).payload()).toList();
        h.assertTrue(impulses.size()==1,"motion_sends_an_impulse_with_zero_energy");
        near(h,impulses.getFirst().apply(new Vec3(0,1.99,0)).length(),3,"Assigned speed has no custom limit");
        near(h,PathData.getImaginaryEnergy(player),0,"Motion consumes no energy");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void playerMotionDoesNotStackAcrossBranches(GameTestHelper h) {
        var player=player(h);var sent=connection(h,player);
        var nodes=List.of(node(CONSTANT,0),node(RATIO,0),node(DIRECTION,3),
            new PathAbilityDesign.Node("self_a",SELF,0,0,0),new PathAbilityDesign.Node("motion_a",MOTION,0,0,0),
            new PathAbilityDesign.Node("self_b",SELF,0,0,0),new PathAbilityDesign.Node("motion_b",MOTION,0,0,0));
        var edges=List.of(new PathAbilityDesign.Edge("root.0","constant"),new PathAbilityDesign.Edge("constant","ratio"),
            new PathAbilityDesign.Edge("ratio","direction"),new PathAbilityDesign.Edge("direction","self_a"),
            new PathAbilityDesign.Edge("self_a","motion_a"),new PathAbilityDesign.Edge("direction","self_b"),new PathAbilityDesign.Edge("self_b","motion_b"));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.MOVE,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,new PathAbilityDesign.Graph(nodes,edges),rules);
        sent.clear();var original=new Vec3(.02,-.0784,.15);player.setDeltaMovement(original);player.hurtMarked=false;
        player.setKnownMovement(new Vec3(.4,-.3,0));flush(player);
        var impulses=sent.stream().filter(packet -> packet instanceof ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((ClientboundCustomPayloadPacket)packet).payload()).toList();
        h.assertTrue(impulses.size()==1,"branches_send_exactly_one_movement_impulse");
        h.assertTrue(sent.stream().noneMatch(packet -> packet instanceof ClientboundSetEntityMotionPacket),
            "no_duplicate_vanilla_velocity_packet");
        var impulse=impulses.getFirst();near(h,impulse.y(),.1,"Repeated motion sets the same speed");
        near(h,PathData.getImaginaryEnergy(player),100,"Combined impulse consumes no energy");
        h.assertTrue(player.getDeltaMovement().equals(original) && !player.hurtMarked,"do_not_schedule_a_second_vanilla_velocity_overwrite");
        var current=new Vec3(-.12,-.0784,.07);var after=impulse.apply(current);
        h.assertTrue(after.distanceTo(new Vec3(0,.1,0))<1e-8,"motion_replaces_the_clients_current_velocity");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void airSupportChangesCollisionAndEditingReleasesIt(GameTestHelper h) {
        var player=player(h);graph(player,node(SELF,0),node(SUPPORT,0));
        PathData.setImaginaryEnergy(player,0);
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);double height=player.getY();
        near(h,PathData.getImaginaryEnergy(player),0,"Support works without energy and does not refund it");
        player.move(MoverType.SELF,new Vec3(0,-.5,0));
        near(h,player.getY(),height,"Air support must physically stop descent");
        h.assertTrue(player.onGround(),"support_participates_in_ground_collision");
        PathAbilityCircuits.save(player,SrpsPaths.TRAILBLAZE,PathAbilityDesign.Graph.EMPTY);
        player.move(MoverType.SELF,new Vec3(0,-.5,0));near(h,player.getY(),height-.5,"Editing removes physical support");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void motionTierScalesAssignedSpeed(GameTestHelper h) {
        var player=player(h);var sent=connection(h,player);
        graph(player,node(CONSTANT,0),node(RATIO,0),node(DIRECTION,3),node(SELF,0),node(MOTION,0).withActionTier(10));sent.clear();
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        var impulse=sent.stream().filter(packet -> packet instanceof ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((ClientboundCustomPayloadPacket)packet).payload()).findFirst().orElseThrow();
        near(h,impulse.y(),.2,"Highest tier applies 100 percent of input");PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void starRailPassBoostsMotion(GameTestHelper h) {
        var pass = PathAccessory.STAR_RAIL_PASS.get();
        for (int strength = 0; strength <= 3; strength++) {
            var player = player(h);
            var sent = connection(h,player);
            PathData.setPathExp(player,pass.path,8);
            pass.purchase(player,0);
            h.assertTrue(pass.progress(player).tier() == 0,"pass_requires_item");
            var ticket = pass.getDefaultInstance();
            player.getInventory().setItem(0,ticket);
            player.getInventory().tick();
            h.assertTrue(ticket.isEmpty() && pass.progress(player).tier() == 1,"ticket_unlocks_first_tier");
            pass.purchaseTo(player,3);
            pass.purchaseTo(player,4);
            h.assertTrue(pass.progress(player).tier() == 3,"pass_has_three_tiers");
            pass.equip(player,0);
            if (strength == 0) PathAccessory.choose(player,0,pass.path,PathAccessory.EMPTY);
            else pass.setStrength(player,strength);
            graph(player,node(CONSTANT,0),node(RATIO,0),node(DIRECTION,3),node(SELF,0),node(MOTION,0).withActionTier(10));
            sent.clear();
            player.setKnownMovement(new Vec3(.1,0,0));
            flush(player);
            var impulse = sent.stream().filter(packet -> packet instanceof ClientboundCustomPayloadPacket)
                .map(packet -> ((ClientboundCustomPayloadPacket)packet).payload()).filter(PathMovementSync.Impulse.class::isInstance)
                .map(PathMovementSync.Impulse.class::cast).findFirst().orElseThrow();
            near(h,impulse.y(),.2 + strength * .02,"motion_speed_for_pass_tier_" + strength);
            PathAbilityMovement.clear(player);
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void waterSupportAndCrouchAreComposed(GameTestHelper h) {
        var player=player(h);var water=BlockPos.containing(player.getX(),player.getY()-1,player.getZ());
        h.getLevel().setBlockAndUpdate(water,Blocks.WATER.defaultBlockState());
        graph(player,node(SELF,0),node(FILTER,1),node(SUPPORT,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);double height=PathAbilityMovement.waterSurface(player);
        player.move(MoverType.SELF,new Vec3(0,-.3,0));near(h,player.getY(),height,"Water surface supports without placing a block");
        player.setShiftKeyDown(true);player.move(MoverType.SELF,new Vec3(0,-.3,0));
        near(h,player.getY(),height-.3,"Crouch releases support");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void collisionPassesOnlyTouchedEntities(GameTestHelper h) {
        var player=prepare(h,new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"CollisionCheck")) {
            @Override public boolean hasDisconnected() {return false;}
        });
        connection(h,player);
        var hit=h.spawn(EntityType.COW,new BlockPos(3,3,1));
        var miss=h.spawn(EntityType.COW,new BlockPos(3,3,3));
        hit.setNoAi(true);miss.setNoAi(true);
        graph(player,SrpsTriggers.HIT,new PathAbilityDesign.Node("collision",COLLISION,0,0),node(HARM,0));
        float hitBefore=hit.getHealth(),missBefore=miss.getHealth();
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        player.move(MoverType.SELF,new Vec3(4,0,0));
        h.runAfterDelay(1,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(hit.getHealth()<hitBefore,"collision_sweeps_default_self_after_activation");
            near(h,miss.getHealth(),missBefore,"nearby_bystander_is_outside_the_sweep");
            h.assertTrue(!player.getData(SrpsPathData.CIRCUIT_STATE).hasPending(),"first_tier_stops_after_one_entity");
            h.succeed();
        });
    }
    @GameTest(template="empty") public static void oneMoverSelectsTheFirstTwoContacts(GameTestHelper h) {
        var player=prepare(h,new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"CollisionOrder")) {
            @Override public boolean hasDisconnected() {return false;}
        });
        connection(h,player);
        var far=h.spawn(EntityType.COW,new BlockPos(5,3,1));
        var middle=h.spawn(EntityType.COW,new BlockPos(4,3,1));
        var hit=h.spawn(EntityType.COW,new BlockPos(3,3,1));

        for(var cow:List.of(hit,middle,far)) {cow.setNoAi(true);cow.setNoGravity(true);}
        var definition=(net.luoshu.srps.neoforge.system.path.content.CollisionNode)COLLISION.definition();
        var collision=definition.configure(new PathAbilityDesign.Node("collision",COLLISION,0,0),2);
        graph(player,SrpsTriggers.HIT,collision,node(HARM,0));
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        player.move(MoverType.SELF,new Vec3(5,0,0));
        h.runAfterDelay(1,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(hit.getHealth()<hit.getMaxHealth() && middle.getHealth()<middle.getMaxHealth(),
                "one_source_selects_two_successive_contacts");
            h.assertTrue(far.getHealth()==far.getMaxHealth(),"last_contact_cannot_take_an_earlier_slot");
            h.succeed();
        });
    }
    @GameTest(template="empty") public static void collisionStrengthFollowsEachMover(GameTestHelper h) {
        var player=prepare(h,new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"CollisionPower")) {
            @Override public boolean hasDisconnected() {return false;}
        });
        connection(h,player);
        var small=h.spawn(EntityType.COW,new BlockPos(3,3,1));
        var large=h.spawn(EntityType.COW,new BlockPos(1,3,3));
        var definition=(net.luoshu.srps.neoforge.system.path.content.CollisionNode)COLLISION.definition();
        var collision=definition.configure(new PathAbilityDesign.Node("collision",COLLISION,0,0),2);
        graph(player,SrpsTriggers.HIT,node(RANGE,0),collision,node(HARM,0));
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var targets=new ArrayList<LivingEntity>();
        for(var source:List.of(small,large)) {
            var scale=source.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
            scale.setBaseValue(source==small?.5:2);
            var target=h.spawn(EntityType.COW,new BlockPos(5,3,5));
            target.setPos(source.getBoundingBox().maxX+target.getBbWidth()/2+.05,source.getY(),source.getZ());
            target.setNoAi(true);target.setNoGravity(true);
            targets.add(target);
            source.move(MoverType.SELF,new Vec3(source==small?.1:.2,0,0));
            scale.setBaseValue(1);
            source.setDeltaMovement(Vec3.ZERO);
        }
        h.runAfterDelay(1,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            near(h,targets.getFirst().getMaxHealth()-targets.getFirst().getHealth(),
                30*(1-Math.exp(-1.0/30)),"shrunk_mover_emits_its_contact_strength");
            near(h,targets.getLast().getMaxHealth()-targets.getLast().getHealth(),
                30*(1-Math.exp(-8.0/30)),"grown_mover_emits_its_own_strength_in_same_tick");
            h.succeed();
        });
    }

    @GameTest(template="empty") public static void resizedBlockForwardsFiveIndividualContacts(GameTestHelper h) {
        var player=prepare(h,new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"BlockContacts")) {
            @Override public boolean hasDisconnected() {return false;}
        });
        connection(h,player);
        var pos=new BlockPos(2,16,2);
        h.setBlock(pos,Blocks.STONE);
        var collision=((CollisionNode)COLLISION.definition()).configure(new PathAbilityDesign.Node("collision",COLLISION,0,0),5);
        var effect=((ExplosionNode)EXPLOSION.definition()).configure(new PathAbilityDesign.Node("effect",EXPLOSION,0,0),
            new ExplosionNode.Settings(ExplosionNode.Mode.DAMAGE_ONLY,1));
        graph(player,SrpsTriggers.BLOCK_INTERACT,new PathAbilityDesign.Node("block",TRANSFIGURE,0,0),
            new PathAbilityDesign.Node("resize",RESIZE,0,0).withActionTier(3),collision,
            new PathAbilityDesign.Node("position",ENTITY_POSITION,0,0),effect);
        PathAbilityExecution.triggerBlock(player,SrpsTriggers.BLOCK_INTERACT,h.absolutePos(pos));
        var block=h.getLevel().getEntitiesOfClass(TransfiguredBlockEntity.class,
            new net.minecraft.world.phys.AABB(h.absolutePos(pos))).getFirst();
        block.setNoGravity(true);
        h.assertTrue(block.getBoundingBox().getZsize()>1.5,"block_grew_before_collision");
        var expected=new ArrayList<Vec3>();
        var explosions=new ArrayList<Vec3>();
        Consumer<ExplosionEvent.Start> listener=event -> explosions.add(event.getExplosion().center());
        for(int batch=0;batch<4;batch++) {
            int size=batch%2==0?2:1;
            h.runAfterDelay(batch+1,() -> {
                for(int i=0;i<size;i++) {
                    var cow=h.spawn(EntityType.COW,pos);
                    cow.setNoAi(true);cow.setNoGravity(true);
                    cow.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
                    cow.setHealth(100);
                    double offset=(.6+cow.getBbWidth()/2)*(i==0?1:-1);
                    cow.setPos(block.getX()+2,block.getY(),block.getZ()+offset);
                    expected.add(cow.position());
                }
                var start=block.position();
                block.move(MoverType.SELF,new Vec3(2,0,0));
                near(h,block.getX()-start.x,2,"block_crossed_the_targets");
                NeoForge.EVENT_BUS.addListener(listener);
                try {PathAbilitySources.tick(new PlayerTickEvent.Post(player));}
                finally {NeoForge.EVENT_BUS.unregister(listener);}
            });
        }
        h.runAfterDelay(5,() -> {
            h.assertTrue(explosions.size()==5 && explosions.containsAll(expected.subList(0,5)),
                "explosion_at_each_of_first_five_contacts: "+explosions);
            h.assertTrue(!player.getData(SrpsPathData.CIRCUIT_STATE).hasPending(),"five_contacts_close_the_window");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=230) public static void collisionSharesLimitAndExpires(GameTestHelper h) {
        var player=prepare(h,new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"CollisionLimit")) {
            @Override public boolean hasDisconnected() {return false;}
        });
        connection(h,player);
        var first=h.spawn(EntityType.COW,new BlockPos(3,3,1));
        var second=h.spawn(EntityType.COW,new BlockPos(1,3,3));
        for(var cow:List.of(first,second)) {cow.setNoAi(true);cow.setNoGravity(true);}
        var definition=(net.luoshu.srps.neoforge.system.path.content.CollisionNode)COLLISION.definition();
        var collision=definition.configure(new PathAbilityDesign.Node("collision",COLLISION,0,0),2);
        graph(player,SrpsTriggers.HIT,node(RANGE,0),collision,node(CONSTANT,0),node(HARM,0));
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var target=h.spawn(EntityType.COW,new BlockPos(5,3,5));
        target.setNoAi(true);target.setNoGravity(true);
        float health=target.getHealth();
        var state=player.getData(SrpsPathData.CIRCUIT_STATE);
        h.runAfterDelay(1,() -> {
            target.setPos(first.position());
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            near(h,target.getHealth(),health-1,"first_source_forwards_contact");
            h.assertTrue(state.hasPending(),"second_slot_remains_open");
        });
        h.runAfterDelay(20,() -> {
            target.setPos(second.position());
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            near(h,target.getHealth(),health-1,"target_cooldown_is_shared_by_sources_for_20_ticks");
            h.assertTrue(state.hasPending(),"contact_during_cooldown_preserves_slot");
        });
        h.runAfterDelay(21,() -> {
            target.setPos(second.position());
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            near(h,target.getHealth(),health-2,"same_target_counts_again_at_tick_20");
            h.assertTrue(!state.hasPending(),"repeat_contact_fills_last_slot");
        });
        h.runAfterDelay(26,() -> {
            graph(player,SrpsTriggers.HIT,collision,node(HARM,0));
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
            h.assertTrue(state.hasPending(),"new_activation_has_its_own_window");
        });
        h.runAfterDelay(225,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            h.assertTrue(state.hasPending(),"window_stays_open_at_tick_199");
        });
        h.runAfterDelay(226,() -> {
            var late=h.spawn(EntityType.COW,new BlockPos(1,3,1));
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            near(h,late.getHealth(),late.getMaxHealth(),"no_contact_admitted_at_tick_200");
            h.assertTrue(!state.hasPending(),"window_expires_at_tick_200");
            h.succeed();
        });
    }
    @GameTest(template="empty") public static void groupMotionRetainsFullValueAndNodeCooldown(GameTestHelper h) {
        var player=player(h);var first=h.spawn(EntityType.COW,new BlockPos(3,3,1));var second=h.spawn(EntityType.COW,new BlockPos(1,3,3));
        first.setNoAi(true);second.setNoAi(true);first.setDeltaMovement(Vec3.ZERO);second.setDeltaMovement(Vec3.ZERO);
        graph(player,node(CONSTANT,0),node(RATIO,3),node(DIRECTION,3),node(RANGE,2),node(MOTION,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        double total=first.getDeltaMovement().length()+second.getDeltaMovement().length();
        near(h,total,1,"All targets receive full motion");
        h.assertTrue(first.getDeltaMovement().y>0 && second.getDeltaMovement().y>0,"both_group_members_must_move");
        graph(player,node(CONSTANT,0),node(RATIO,3),node(DIRECTION,3),node(RANGE,2),node(MOTION,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        near(h,first.getDeltaMovement().length()+second.getDeltaMovement().length(),total,"Editing cannot reset node cooldown");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void rangeSelectsAllEntityTypesWithoutTruncation(GameTestHelper h) {
        var player=player(h);h.getLevel().addNewPlayer(player);
        var items=new ArrayList<ItemEntity>();
        for(int i=0;i<80;i++) {
            var item=new ItemEntity(h.getLevel(),player.getX()+1,player.getY(),player.getZ(),new ItemStack(Items.STONE));
            item.setDeltaMovement(Vec3.ZERO);h.getLevel().addFreshEntity(item);items.add(item);
        }
        var selected=PathAbilityExecution.rangeTargets(player,player,12,false);
        h.assertTrue(selected.containsAll(items) && selected.contains(player),"range_truncated_or_excluded_nonliving_entities_self");
        h.assertTrue(!PathAbilityExecution.rangeTargets(player,player,12,true).contains(player),"exclude_self_option_ignored");
        var center=items.getFirst();center.setPos(player.getX()+10,player.getY(),player.getZ());
        h.assertTrue(PathAbilityExecution.rangeTargets(player,center,1,true).contains(center),"event_center_query_excluded_center");
        h.assertTrue(!PathAbilityExecution.rangeTargets(player,player,1,true).contains(center),"self_center_query_used_event_center");
        center.setPos(player.getX()+1,player.getY(),player.getZ());
        graph(player,node(CONSTANT,0),node(RATIO,3),node(DIRECTION,3),node(RANGE,2),node(MOTION,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        for(var item:items)near(h,item.getDeltaMovement().y,.5,"Crowded nonliving targets must receive full motion");
        for(var item:items)item.discard();
        PathAbilityMovement.clear(player);h.getLevel().removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);h.succeed();
    }
}
