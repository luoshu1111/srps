package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.network.PathMovementSync;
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
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;

// 验证真实运动钩子、物理承托、集合筛选与服务端运动预算。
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
    private static List<net.minecraft.network.protocol.Packet<?>> connection(GameTestHelper h,ServerPlayer player) {
        var sent=new ArrayList<net.minecraft.network.protocol.Packet<?>>();
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {sent.add(packet);}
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
        h.assertTrue(!PathAbilityMovement.jumping(player),"Falling does not start a jump");
        player.setOnGround(true);player.jumpFromGround();player.setOnGround(false);
        h.assertTrue(PathAbilityMovement.jumping(player),"Actual jump event starts the judgment");
        player.setDeltaMovement(0,-.2,0);
        h.assertTrue(PathAbilityMovement.jumping(player),"The descending part of a jump remains active");
        h.runAfterDelay(1,() -> {
            player.setOnGround(true);
            h.assertTrue(!PathAbilityMovement.jumping(player),"Landing ends the judgment");
            player.jumpFromGround();player.setOnGround(false);connection(h,player);
            player.connection.teleport(player.getX()+2,player.getY(),player.getZ(),0,0);
            h.assertTrue(!PathAbilityMovement.jumping(player),"Teleport clears jump state");
            PathAbilityMovement.clear(player);h.succeed();
        });
    }
    @GameTest(template="empty") public static void firstJudgmentBecomesInterfaceCondition(GameTestHelper h) {
        var player=player(h);graph(player,SrpsTriggers.MOVE);
        var judgment=node(SPRINTING,1);var before=PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE);
        double budget=PathAbilityCircuits.remaining(player,SrpsPaths.TRAILBLAZE,"root.0");
        h.assertTrue(PathAbilityCircuits.canConnect(player,SrpsPaths.TRAILBLAZE,"root.0",judgment),"First judgment is selectable");
        PathAbilityEditHistory.begin(player,SrpsPaths.TRAILBLAZE);
        PathAbilityEditHistory.edit(player,SrpsPaths.TRAILBLAZE,() -> PathAbilityCircuits.place(player,SrpsPaths.TRAILBLAZE,"root.0",judgment));
        var installed=PathAbilitySources.rule(player,SrpsPaths.TRAILBLAZE,0);
        h.assertTrue(installed.modifiers().equals(List.of(new PathAbilityRule.Condition(SPRINTING,1))),"First judgment keeps its parameters in the condition slot");
        h.assertTrue(PathAbilityCircuits.graph(player,SrpsPaths.TRAILBLAZE).equals(before.graph()),"Automatic condition leaves no graph node or edge");
        near(h,PathAbilityCircuits.remaining(player,SrpsPaths.TRAILBLAZE,"root.0"),budget,"Automatic condition is free");
        PathAbilityEditHistory.restore(player,SrpsPaths.TRAILBLAZE,false);
        h.assertTrue(PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).equals(before),"Undo restores the source and graph together");
        PathAbilityEditHistory.restore(player,SrpsPaths.TRAILBLAZE,true);
        h.assertTrue(PathAbilitySources.rule(player,SrpsPaths.TRAILBLAZE,0).equals(installed),"Redo restores the condition");
        PathAbilityCircuits.place(player,SrpsPaths.TRAILBLAZE,"root.0",judgment.withPreset(0));
        h.assertTrue(PathAbilitySources.rule(player,SrpsPaths.TRAILBLAZE,0).modifiers().equals(List.of(new PathAbilityRule.Condition(SPRINTING))),"Selecting the same judgment updates it without duplicating slots");
        graph(player,SrpsTriggers.MOVE,node(CONSTANT,0),node(HEAL,0));
        PathAbilityCircuits.place(player,SrpsPaths.TRAILBLAZE,"constant",judgment);
        h.assertTrue(PathAbilityCircuits.graph(player,SrpsPaths.TRAILBLAZE).nodes().contains(judgment),"A downstream judgment remains a graph node");
        h.assertTrue(PathAbilitySources.rule(player,SrpsPaths.TRAILBLAZE,0).modifiers().isEmpty(),"A downstream judgment does not change source conditions");
        var snapshot=PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE);
        h.assertTrue(!PathAbilityCircuits.canConnect(player,SrpsPaths.TRAILBLAZE,"root.1",node(JUMPING,0)),"Missing trigger blocks automatic installation");
        boolean rejected=false;
        try {PathAbilityCircuits.place(player,SrpsPaths.TRAILBLAZE,"root.1",node(JUMPING,0));}
        catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).equals(snapshot),"Rejected installation leaves graph and rules unchanged");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void connectedJudgmentMovesIntoInterfaceAtomically(GameTestHelper h) {
        var player=player(h);var judgment=node(JUMPING,0);var heal=node(HEAL,0);
        graph(player,judgment,heal);var before=PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE);
        double remaining=PathAbilityCircuits.remaining(player,SrpsPaths.TRAILBLAZE,"root.0");
        h.assertTrue(PathAbilityCircuits.canConnect(player,SrpsPaths.TRAILBLAZE,"root.0",judgment),"Existing first judgment can move into its interface");
        PathAbilityEditHistory.begin(player,SrpsPaths.TRAILBLAZE);
        PathAbilityEditHistory.edit(player,SrpsPaths.TRAILBLAZE,() -> PathAbilityCircuits.connectConfigured(player,SrpsPaths.TRAILBLAZE,"root.0",judgment.id(),judgment.withPreset(1)));
        var installed=PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE);
        h.assertTrue(installed.graph().nodes().equals(List.of(heal)) && installed.graph().edges().equals(List.of(new PathAbilityDesign.Edge("root.0",heal.id()))),"Moving judgment removes it and reconnects its downstream node");
        h.assertTrue(installed.rules().getFirst().modifiers().equals(List.of(new PathAbilityRule.Condition(JUMPING,1))),"Reconnect keeps confirmed parameters");
        near(h,PathAbilityCircuits.remaining(player,SrpsPaths.TRAILBLAZE,"root.0"),remaining+judgment.cost(SrpsPaths.TRAILBLAZE),"Removed graph judgment releases its fee");
        PathAbilityEditHistory.restore(player,SrpsPaths.TRAILBLAZE,false);
        h.assertTrue(PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).equals(before),"Undo restores node, edges and conditions together");
        PathAbilityEditHistory.restore(player,SrpsPaths.TRAILBLAZE,true);
        h.assertTrue(PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).equals(installed),"Redo restores the entire conversion");
        graph(player,judgment,heal);
        var rules=new ArrayList<>(PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).rules());rules.set(1,new PathAbilityRule(SrpsTriggers.MOVE,List.of()));
        var a=heal.relocated("a",0,0);var b=heal.relocated("b",0,0);
        var full=new PathAbilityDesign.Graph(List.of(judgment,heal,a,b),List.of(new PathAbilityDesign.Edge("root.0",judgment.id()),
            new PathAbilityDesign.Edge(judgment.id(),heal.id()),new PathAbilityDesign.Edge("root.1",a.id()),new PathAbilityDesign.Edge("root.1",b.id())));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,full,rules);
        var snapshot=PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE);
        h.assertTrue(!PathAbilityCircuits.canConnect(player,SrpsPaths.TRAILBLAZE,"root.1",judgment),"Downstream edges cannot overflow interface fanout");
        boolean rejected=false;
        try {PathAbilityCircuits.connect(player,SrpsPaths.TRAILBLAZE,"root.1",judgment.id());}
        catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathAbilityPresets.capture(player,SrpsPaths.TRAILBLAZE).equals(snapshot),"Invalid conversion does not partially remove a node or install a condition");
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
            if(override)nodes.add(node(READ,0));
            nodes.add(node(DIRECTION,3));nodes.add(node(MOTION,0).withActionTier(10));
            graph(player,nodes.toArray(PathAbilityDesign.Node[]::new));sent.clear();player.setKnownMovement(new Vec3(.1,0,0));flush(player);
            var impulse=sent.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
                && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)packet).payload()).findFirst().orElseThrow();
            near(h,impulse.y(),override?.2:2,"Motion uses initial one or explicit number and defaults to self");PathAbilityMovement.clear(player);
            var supported=player(h);var packets=connection(h,supported);
            if(override)graph(supported,node(CONSTANT,0),node(SUPPORT,0).withActionTier(10));
            else graph(supported,node(SUPPORT,0).withActionTier(10));
            packets.clear();supported.setKnownMovement(new Vec3(.1,0,0));flush(supported);
            var support=packets.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
                && custom.payload() instanceof PathMovementSync).map(packet -> (PathMovementSync)((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)packet).payload()).findFirst().orElseThrow();
            near(h,support.ticks(),override?40:80,"Support scales initial duration or explicit seconds");PathAbilityMovement.clear(supported);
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
        h.assertTrue(player.getData(SrpsPathData.CIRCUIT_STATE).status().equals("sentinel"),"No stale movement retrigger");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void blockedMovementAndTeleportAreIgnored(GameTestHelper h) {
        var player=player(h);graph(player,node(SELF,0),node(SUPPORT,0));
        var wall=h.absolutePos(new BlockPos(2,3,1));h.getLevel().setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        player.setPos(wall.getX()-player.getBbWidth()/2.0,wall.getY(),wall.getZ()+.5);
        player.getData(SrpsPathData.CIRCUIT_STATE).status("sentinel");
        player.move(MoverType.SELF,new Vec3(.5,0,0));flush(player);
        h.assertTrue(player.getData(SrpsPathData.CIRCUIT_STATE).status().equals("sentinel"),"Fully blocked motion must not trigger");
        connection(h,player);
        player.setKnownMovement(new Vec3(.1,0,0));
        player.connection.teleport(player.getX(),player.getY()+2,player.getZ(),0,0,Set.of());flush(player);
        near(h,PathData.getImaginaryEnergy(player),100,"Teleport clears pending movement");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void acceptedPacketsTriggerAndRejectedPacketsDoNot(GameTestHelper h) {
        var player=player(h);graph(player,node(READ,0),node(RATIO,0),node(SELF,0),node(HEAL,0));connection(h,player);h.getLevel().addNewPlayer(player);
        float before=player.getHealth();
        player.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(player.getX()+.3,player.getY(),player.getZ(),false));
        flush(player);near(h,player.getHealth(),before+.06,"Accepted network movement must trigger exactly once");
        player.getData(SrpsPathData.CIRCUIT_STATE).status("sentinel");
        player.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(player.getX()+1000,player.getY(),player.getZ(),false));
        flush(player);h.assertTrue(player.getData(SrpsPathData.CIRCUIT_STATE).status().equals("sentinel"),"Rejected movement must not trigger");
        PathAbilityMovement.clear(player);h.getLevel().removePlayerImmediately(player,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);h.succeed();
    }
    @GameTest(template="empty") public static void serverVehicleMovementIncludesPassengers(GameTestHelper h) {
        var player=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"MovementRider"),net.minecraft.server.level.ClientInformation.createDefault());
        connection(h,player);prepare(h,player);h.getLevel().addNewPlayer(player);
        var boat=h.spawn(EntityType.BOAT,new BlockPos(1,3,1));
        h.assertTrue(player.startRiding(boat,true),"Test rider must mount");
        graph(player,node(READ,0),node(RATIO,0),node(SELF,0),node(HEAL,0));float before=player.getHealth();
        boat.move(MoverType.SELF,new Vec3(.4,0,0));flush(player);
        near(h,player.getHealth(),before+.08,"Vehicle physical movement must reach rider trigger");
        player.stopRiding();PathAbilityMovement.clear(player);h.getLevel().removePlayerImmediately(player,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);h.succeed();
    }
    @GameTest(template="empty") public static void movementWithoutEnergyHasNoSpeedCap(GameTestHelper h) {
        var player=player(h);graph(player,node(CONSTANT,0),node(RATIO,3),node(DIRECTION,3),node(SELF,0),node(MOTION,0));
        var sent=connection(h,player);
        PathData.setImaginaryEnergy(player,0);player.setDeltaMovement(Vec3.ZERO);
        player.setKnownMovement(new Vec3(0,1.99,0));flush(player);
        var impulses=sent.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)packet).payload()).toList();
        h.assertTrue(impulses.size()==1,"Motion sends an impulse with zero energy");
        near(h,impulses.getFirst().apply(new Vec3(0,1.99,0)).length(),2.99,"Acceleration has no custom speed limit");
        near(h,PathData.getImaginaryEnergy(player),0,"Capped motion consumes no energy");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void playerMotionIsOneRelativeImpulseAcrossBranches(GameTestHelper h) {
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
        var impulses=sent.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)packet).payload()).toList();
        h.assertTrue(impulses.size()==1,"Branches send exactly one movement impulse");
        h.assertTrue(sent.stream().noneMatch(packet -> packet instanceof net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket),
            "Do not send absolute velocity alongside relative movement");
        var impulse=impulses.getFirst();near(h,impulse.y(),.4,"Both branches retain full effect");
        near(h,PathData.getImaginaryEnergy(player),100,"Combined impulse consumes no energy");
        h.assertTrue(player.getDeltaMovement().equals(original) && !player.hurtMarked,"Do not schedule a second vanilla velocity overwrite");
        var current=new Vec3(-.12,-.0784,.07);var after=impulse.apply(current);
        near(h,after.x,current.x,"Retain the client's newer strafe direction");
        near(h,after.y,current.y+.4,"Retain gravity while adding the impulse");
        near(h,after.z,current.z,"Retain the client's newer lateral movement");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void airSupportChangesCollisionAndEditingReleasesIt(GameTestHelper h) {
        var player=player(h);graph(player,node(SELF,0),node(SUPPORT,0));
        PathData.setImaginaryEnergy(player,0);
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);double height=player.getY();
        near(h,PathData.getImaginaryEnergy(player),0,"Support works without energy and does not refund it");
        player.move(MoverType.SELF,new Vec3(0,-.5,0));
        near(h,player.getY(),height,"Air support must physically stop descent");
        h.assertTrue(player.onGround(),"Support participates in ground collision");
        PathAbilityCircuits.save(player,SrpsPaths.TRAILBLAZE,PathAbilityDesign.Graph.EMPTY);
        player.move(MoverType.SELF,new Vec3(0,-.5,0));near(h,player.getY(),height-.5,"Editing removes physical support");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void motionTiersScaleBothModes(GameTestHelper h) {
        for(int mode=0;mode<2;mode++) {
            var player=player(h);var sent=connection(h,player);
            graph(player,node(CONSTANT,0),node(RATIO,2),node(DIRECTION,3),node(SELF,0),node(MOTION,0).withMotion(mode,10));sent.clear();
            player.setKnownMovement(new Vec3(0,.03,0));flush(player);
            var impulse=sent.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
                && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)packet).payload()).findFirst().orElseThrow();
            double expected=mode==0?.1:.07;
            near(h,impulse.y(),expected,"Tier ten doubles strength and preserves the chosen mode");
            near(h,PathData.getImaginaryEnergy(player),100,"Tier consumes no energy");
            PathAbilityMovement.clear(player);
        }
        var player=player(h);var sent=connection(h,player);
        graph(player,node(CONSTANT,0),node(RATIO,0),node(DIRECTION,3),node(SELF,0),node(MOTION,0).withMotion(0,10));sent.clear();
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        var impulse=sent.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)packet).payload()).findFirst().orElseThrow();
        near(h,impulse.y(),.4,"Highest tier scales input to 200 percent");PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void waterSupportAndCrouchAreComposed(GameTestHelper h) {
        var player=player(h);var water=BlockPos.containing(player.getX(),player.getY()-1,player.getZ());
        h.getLevel().setBlockAndUpdate(water,Blocks.WATER.defaultBlockState());
        graph(player,node(SELF,0),node(FILTER,2),node(SUPPORT,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);double height=PathAbilityMovement.waterSurface(player);
        player.move(MoverType.SELF,new Vec3(0,-.3,0));near(h,player.getY(),height,"Water surface supports without placing a block");
        player.setShiftKeyDown(true);player.move(MoverType.SELF,new Vec3(0,-.3,0));
        near(h,player.getY(),height-.3,"Crouch releases support");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void contactFilterDoesNotDamageNearbyBystanders(GameTestHelper h) {
        var player=player(h);var hit=h.spawn(EntityType.COW,new BlockPos(3,3,1));var miss=h.spawn(EntityType.COW,new BlockPos(3,3,3));
        hit.setNoAi(true);miss.setNoAi(true);
        graph(player,node(READ,0),node(RATIO,0),node(RANGE,2),node(FILTER,0),node(HARM,0));
        float hitBefore=hit.getHealth(),missBefore=miss.getHealth();
        player.move(MoverType.SELF,new Vec3(3,0,0));flush(player);
        h.assertTrue(hit.getHealth()<hitBefore,"Swept contact must reach existing damage result");
        near(h,miss.getHealth(),missBefore,"Range is not contact");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void groupMotionRetainsFullValueAndNodeCooldown(GameTestHelper h) {
        var player=player(h);var first=h.spawn(EntityType.COW,new BlockPos(3,3,1));var second=h.spawn(EntityType.COW,new BlockPos(1,3,3));
        first.setNoAi(true);second.setNoAi(true);first.setDeltaMovement(Vec3.ZERO);second.setDeltaMovement(Vec3.ZERO);
        graph(player,node(CONSTANT,0),node(RATIO,3),node(DIRECTION,3),node(RANGE,2),node(MOTION,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        double total=first.getDeltaMovement().length()+second.getDeltaMovement().length();
        near(h,total,2,"All targets receive full motion");
        h.assertTrue(first.getDeltaMovement().y>0 && second.getDeltaMovement().y>0,"Both group members must move");
        graph(player,node(CONSTANT,0),node(RATIO,3),node(DIRECTION,3),node(RANGE,2),node(MOTION,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        near(h,first.getDeltaMovement().length()+second.getDeltaMovement().length(),total,"Editing cannot reset node cooldown");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void rangeSelectsAllEntityTypesWithoutTruncation(GameTestHelper h) {
        var player=player(h);h.getLevel().addNewPlayer(player);
        var items=new ArrayList<net.minecraft.world.entity.item.ItemEntity>();
        for(int i=0;i<80;i++) {
            var item=new net.minecraft.world.entity.item.ItemEntity(h.getLevel(),player.getX()+1,player.getY(),player.getZ(),new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE));
            item.setDeltaMovement(Vec3.ZERO);h.getLevel().addFreshEntity(item);items.add(item);
        }
        var selected=PathAbilityExecution.rangeTargets(player,player,12,false);
        h.assertTrue(selected.containsAll(items) && selected.contains(player),"Range truncated or excluded nonliving entities/self");
        h.assertTrue(!PathAbilityExecution.rangeTargets(player,player,12,true).contains(player),"Exclude-self option ignored");
        var center=items.getFirst();center.setPos(player.getX()+10,player.getY(),player.getZ());
        h.assertTrue(PathAbilityExecution.rangeTargets(player,center,1,true).contains(center),"Event-center query excluded center");
        h.assertTrue(!PathAbilityExecution.rangeTargets(player,player,1,true).contains(center),"Self-center query used event center");
        center.setPos(player.getX()+1,player.getY(),player.getZ());
        graph(player,node(CONSTANT,0),node(RATIO,3),node(DIRECTION,3),node(RANGE,2),node(MOTION,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        for(var item:items)near(h,item.getDeltaMovement().y,1,"Crowded nonliving targets must receive full motion");
        for(var item:items)item.discard();
        PathAbilityMovement.clear(player);h.getLevel().removePlayerImmediately(player,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);h.succeed();
    }
}
