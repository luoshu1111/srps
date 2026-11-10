package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.ability.*;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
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
import static net.luoshu.srps.neoforge.path.general.ability.PathAbilityDesign.Kind.*;

// 验证真实运动钩子、物理承托、集合筛选与服务端运动预算。
@GameTestHolder("srps_movement")
@PrefixGameTestTemplate(false)
public final class AbilityMovementGameTests {
    private static ServerPlayer player(GameTestHelper h) {
        return prepare(h,new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"MovementCheck")));
    }
    private static ServerPlayer prepare(GameTestHelper h,ServerPlayer player) {
        var pos=h.absolutePos(new BlockPos(1,3,1));player.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        PathRewards.unlock(player,PathType.TRAILBLAZE);PathData.setLevel(player,PathType.TRAILBLAZE,100);
        MainPathManager.select(player,PathType.TRAILBLAZE);PathData.setImaginaryEnergy(player,100);
        player.setHealth(player.getMaxHealth()-4);return player;
    }
    private static PathAbilityDesign.Node node(PathAbilityDesign.Kind kind,int preset) {
        return new PathAbilityDesign.Node(kind.getSerializedName(),kind,0,0,preset);
    }
    private static void graph(ServerPlayer player,PathAbilityDesign.Node... nodes) {
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.length;i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes[i-1].id(),nodes[i].id()));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(PathAbilityRule.Trigger.MOVE,List.of()));
        PathAbilityCircuits.applyPreset(player,PathType.TRAILBLAZE,new PathAbilityDesign.Graph(List.of(nodes),edges),rules);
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
    @GameTest(template="empty") public static void physicalMovementIsMergedAndPositionsDoNotTrigger(GameTestHelper h) {
        var player=player(h);graph(player,node(READ,0),node(RATIO,0),node(SELF,0),node(HEAL,0));
        float health=player.getHealth();player.setPos(player.getX()+.1,player.getY(),player.getZ());flush(player);
        near(h,player.getHealth(),health,"setPos is not physical movement");
        player.move(MoverType.SELF,new Vec3(.2,0,0));player.move(MoverType.PISTON,new Vec3(.3,0,0));flush(player);
        near(h,player.getHealth(),health+.1,"Both actual moves combine into one event");
        near(h,PathData.getImaginaryEnergy(player),99.8,"Merged event charges actual result");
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
    @GameTest(template="empty") public static void movementRequiresEnergyAndCapsSpeed(GameTestHelper h) {
        var player=player(h);graph(player,node(READ,3),node(RATIO,3),node(DIRECTION,3),node(SELF,0),node(MOTION,0));
        var sent=connection(h,player);
        PathData.setImaginaryEnergy(player,0);player.setDeltaMovement(Vec3.ZERO);
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        near(h,player.getDeltaMovement().length(),0,"No energy means no velocity change");
        PathData.setImaginaryEnergy(player,100);player.setKnownMovement(new Vec3(0,1.99,0));flush(player);
        var impulses=sent.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)packet).payload()).toList();
        h.assertTrue(impulses.size()==1,"Only paid motion sends an impulse");
        near(h,impulses.getFirst().apply(new Vec3(0,1.99,0)).length(),2,"Repeated acceleration must stop at speed limit");
        near(h,PathData.getImaginaryEnergy(player),99.98,"Only actual capped change costs energy");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void playerMotionIsOneRelativeImpulseAcrossBranches(GameTestHelper h) {
        var player=player(h);var sent=connection(h,player);
        var nodes=List.of(node(READ,3),node(RATIO,0),node(DIRECTION,3),
            new PathAbilityDesign.Node("self_a",SELF,0,0,0),new PathAbilityDesign.Node("motion_a",MOTION,0,0,0),
            new PathAbilityDesign.Node("self_b",SELF,0,0,0),new PathAbilityDesign.Node("motion_b",MOTION,0,0,0));
        var edges=List.of(new PathAbilityDesign.Edge("root.0","read"),new PathAbilityDesign.Edge("read","ratio"),
            new PathAbilityDesign.Edge("ratio","direction"),new PathAbilityDesign.Edge("direction","self_a"),
            new PathAbilityDesign.Edge("self_a","motion_a"),new PathAbilityDesign.Edge("direction","self_b"),new PathAbilityDesign.Edge("self_b","motion_b"));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(PathAbilityRule.Trigger.MOVE,List.of()));
        PathAbilityCircuits.applyPreset(player,PathType.TRAILBLAZE,new PathAbilityDesign.Graph(nodes,edges),rules);
        sent.clear();var original=new Vec3(.02,-.0784,.15);player.setDeltaMovement(original);player.hurtMarked=false;
        player.setKnownMovement(new Vec3(.4,-.3,0));flush(player);
        var impulses=sent.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)packet).payload()).toList();
        h.assertTrue(impulses.size()==1,"Branches send exactly one movement impulse");
        h.assertTrue(sent.stream().noneMatch(packet -> packet instanceof net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket),
            "Do not send absolute velocity alongside relative movement");
        var impulse=impulses.getFirst();near(h,impulse.y(),.2,"Both branches share one paid impulse");
        near(h,PathData.getImaginaryEnergy(player),99.6,"Only the combined actual impulse is charged");
        h.assertTrue(player.getDeltaMovement().equals(original) && !player.hurtMarked,"Do not schedule a second vanilla velocity overwrite");
        var current=new Vec3(-.12,-.0784,.07);var after=impulse.apply(current);
        near(h,after.x,current.x,"Retain the client's newer strafe direction");
        near(h,after.y,current.y+.2,"Retain gravity while adding the impulse");
        near(h,after.z,current.z,"Retain the client's newer lateral movement");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void airSupportChangesCollisionAndEditingReleasesIt(GameTestHelper h) {
        var player=player(h);graph(player,node(SELF,0),node(SUPPORT,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);double height=player.getY();
        player.move(MoverType.SELF,new Vec3(0,-.5,0));
        near(h,player.getY(),height,"Air support must physically stop descent");
        h.assertTrue(player.onGround(),"Support participates in ground collision");
        PathAbilityCircuits.save(player,PathType.TRAILBLAZE,PathAbilityDesign.Graph.EMPTY);
        player.move(MoverType.SELF,new Vec3(0,-.5,0));near(h,player.getY(),height-.5,"Editing removes physical support");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void motionTiersScaleBothModesWithinBudget(GameTestHelper h) {
        for(int mode=0;mode<2;mode++) {
            var player=player(h);var sent=connection(h,player);
            graph(player,node(READ,3),node(RATIO,2),node(DIRECTION,3),node(SELF,0),node(MOTION,0).withMotion(mode,4));sent.clear();
            player.setKnownMovement(new Vec3(0,.03,0));flush(player);
            var impulse=sent.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
                && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)packet).payload()).findFirst().orElseThrow();
            double expected=mode==0?.1:.07;
            near(h,impulse.y(),expected,"Tier four doubles strength and preserves the chosen mode");
            near(h,PathData.getImaginaryEnergy(player),100-expected*2,"Tier charges actual output energy");
            PathAbilityMovement.clear(player);
        }
        var player=player(h);var sent=connection(h,player);
        graph(player,node(READ,3),node(RATIO,0),node(DIRECTION,3),node(SELF,0),node(MOTION,0).withMotion(0,9));sent.clear();
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        var impulse=sent.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof PathMovementSync.Impulse).map(packet -> (PathMovementSync.Impulse)((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)packet).payload()).findFirst().orElseThrow();
        near(h,impulse.y(),.25,"Highest tier still respects shared per-tick allowance");PathAbilityMovement.clear(player);h.succeed();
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
    @GameTest(template="empty") public static void groupMotionSharesBudgetAndCannotResetItByEditing(GameTestHelper h) {
        var player=player(h);var first=h.spawn(EntityType.COW,new BlockPos(3,3,1));var second=h.spawn(EntityType.COW,new BlockPos(1,3,3));
        first.setNoAi(true);second.setNoAi(true);first.setDeltaMovement(Vec3.ZERO);second.setDeltaMovement(Vec3.ZERO);
        graph(player,node(READ,3),node(RATIO,3),node(DIRECTION,3),node(RANGE,2),node(MOTION,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        double total=first.getDeltaMovement().length()+second.getDeltaMovement().length();
        near(h,total,.25,"All targets share motion budget");
        h.assertTrue(first.getDeltaMovement().y>0 && second.getDeltaMovement().y>0,"Both group members must move");
        graph(player,node(READ,3),node(RATIO,3),node(DIRECTION,3),node(RANGE,2),node(MOTION,0));
        player.setKnownMovement(new Vec3(.1,0,0));flush(player);
        near(h,first.getDeltaMovement().length()+second.getDeltaMovement().length(),total,"Editing cannot reset movement budget");
        PathAbilityMovement.clear(player);h.succeed();
    }
}
