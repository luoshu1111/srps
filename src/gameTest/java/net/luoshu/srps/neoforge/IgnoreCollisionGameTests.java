package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

// 验证穿透、重力、免伤、实体传递及承托与到期恢复。
@GameTestHolder("srps_phase")
@PrefixGameTestTemplate(false)
public final class IgnoreCollisionGameTests {
    @GameTest(template="empty")
    public static void omittedEntityDefaultsToSelf(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"PhaseSelf"));
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,4,2))));
        PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);
        MainPathManager.select(player,SrpsPaths.TRAILBLAZE);
        var nodes=List.of(new PathAbilityDesign.Node("phase",IGNORE_COLLISION,0,0),new PathAbilityDesign.Node("support",SUPPORT,0,0));
        var edges=List.of(new PathAbilityDesign.Edge("root.0","phase"),new PathAbilityDesign.Edge("phase","support"));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,new PathAbilityDesign.Graph(nodes,edges),rules);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(PhasingEntities.active(player),"Omitted entity defaults to self");
        double y=player.getY();player.move(MoverType.SELF,new Vec3(0,-.5,0));
        h.assertTrue(Math.abs(player.getY()-y)<.001,"Default self is provided to downstream support");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty")
    public static void unbreakableWallsAndFloorsRemainSolid(GameTestHelper h) {
        var owner=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"ProtectedPhase"));
        var pos=h.absolutePos(new BlockPos(2,4,2));owner.setPos(Vec3.atBottomCenterOf(pos));
        var mob=h.spawn(EntityType.PIG,new BlockPos(2,4,2));mob.setNoAi(true);
        PhasingEntities.apply(owner,List.of(mob),3);
        for(var block:List.of(Blocks.BEDROCK,Blocks.COMMAND_BLOCK,Blocks.CHAIN_COMMAND_BLOCK,Blocks.REPEATING_COMMAND_BLOCK,Blocks.BARRIER,Blocks.END_PORTAL_FRAME)) {
            h.getLevel().setBlock(pos.below(),block.defaultBlockState(),3);
            h.getLevel().setBlock(pos.east(),block.defaultBlockState(),3);
            h.getLevel().setBlock(pos.east().above(),block.defaultBlockState(),3);
            mob.setPos(Vec3.atBottomCenterOf(pos));
            mob.move(MoverType.SELF,new Vec3(3,-2,0));
            double floor=pos.getY()-1+block.defaultBlockState().getCollisionShape(h.getLevel(),pos.below()).max(net.minecraft.core.Direction.Axis.Y);
            h.assertTrue(mob.getX()<pos.getX()+1 && Math.abs(mob.getY()-floor)<.001,"Unbreakable wall and floor block sweeping movement: "+block);
        }
        h.getLevel().setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        h.getLevel().setBlock(pos.east(),Blocks.STONE.defaultBlockState(),3);
        h.getLevel().setBlock(pos.east().above(),Blocks.STONE.defaultBlockState(),3);
        mob.setPos(Vec3.atBottomCenterOf(pos));mob.move(MoverType.SELF,new Vec3(3,-2,0));
        h.assertTrue(Math.abs(mob.getY()-pos.getY()+2)<.001 && mob.getX()>pos.getX()+3,"Ordinary stone still permits phasing");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void playerPacketsCrossWallsAndClearOnTeleport(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"PhasePackets"));
        var pos=h.absolutePos(new BlockPos(2,4,2));player.setPos(Vec3.atBottomCenterOf(pos));
        var packets=new ArrayList<net.minecraft.network.protocol.Packet<?>>();
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {packets.add(packet);}
        };
        h.getLevel().addNewPlayer(player);
        h.getLevel().setBlock(pos.east(),Blocks.STONE.defaultBlockState(),3);
        h.getLevel().setBlock(pos.east().above(),Blocks.STONE.defaultBlockState(),3);
        PhasingEntities.apply(player,List.of(player),3);
        h.assertTrue(packets.stream().anyMatch(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof net.luoshu.srps.neoforge.network.PathMovementSync.Phase phase && phase.ticks()==60),"Explicit duration synchronized");
        double destination=player.getX()+1;
        player.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(destination,player.getY(),player.getZ(),false));
        h.assertTrue(Math.abs(player.getX()-destination)<.001,"Server accepts phased movement into a wall");
        h.getLevel().setBlock(pos.east().below(),Blocks.BARRIER.defaultBlockState(),3);
        double beforeY=player.getY();
        player.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(player.getX(),beforeY-2,player.getZ(),false));
        h.assertTrue(Math.abs(player.getY()-beforeY)<.001,"Server rejects vertical packets crossing a barrier");
        player.connection.teleport(player.getX(),player.getY()+2,player.getZ(),0,0,Set.of());
        h.assertTrue(!PhasingEntities.active(player),"Teleport clears phase state");
        h.getLevel().removePlayerImmediately(player,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=40)
    public static void collisionSupportDamageAndExpiry(GameTestHelper h) {
        var owner=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"PhaseCheck"));
        var pos=h.absolutePos(new BlockPos(2,4,2));owner.setPos(Vec3.atBottomCenterOf(pos));
        var mob=h.spawn(EntityType.PIG,new BlockPos(2,4,2));mob.setNoAi(true);
        h.getLevel().setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        h.getLevel().setBlock(pos.east(),Blocks.STONE.defaultBlockState(),3);
        h.getLevel().setBlock(pos.east().above(),Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(PhasingEntities.apply(owner,List.of(mob),Double.NaN).isEmpty(),"Invalid duration rejected");
        PathRewards.unlock(owner,SrpsPaths.TRAILBLAZE);PathData.setLevel(owner,SrpsPaths.TRAILBLAZE,100);
        MainPathManager.select(owner,SrpsPaths.TRAILBLAZE);
        var nodes=List.of(new PathAbilityDesign.Node("other",OTHER,0,0),new PathAbilityDesign.Node("phase",IGNORE_COLLISION,0,0),
            new PathAbilityDesign.Node("direction",DIRECTION,0,0,3),new PathAbilityDesign.Node("motion",MOTION,0,0));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(owner,SrpsPaths.TRAILBLAZE,new PathAbilityDesign.Graph(nodes,edges),rules);
        PathAbilityExecution.trigger(owner,SrpsTriggers.HIT,mob,1);
        h.assertTrue(PhasingEntities.active(mob) && mob.getDeltaMovement().y>0,"Action passes affected entity downstream");
        h.assertTrue(!mob.noPhysics && !mob.isNoGravity(),"Vanilla gravity and rendering state remain intact");
        double x=mob.getX(),y=mob.getY();
        mob.move(MoverType.SELF,new Vec3(1,-.5,0));
        h.assertTrue(Math.abs(mob.getX()-x-1)<.001 && Math.abs(mob.getY()-y+.5)<.001,"Passes through wall and floor");
        float health=mob.getHealth();mob.hurt(mob.damageSources().inWall(),5);mob.hurt(mob.damageSources().cramming(),5);
        h.assertTrue(mob.getHealth()==health,"Wall suffocation and entity cramming are prevented");
        for(var source:List.of(mob.damageSources().fall(),mob.damageSources().generic(),mob.damageSources().inFire())) {
            mob.invulnerableTime=0;float before=mob.getHealth();mob.hurt(source,1);
            h.assertTrue(mob.getHealth()<before,"Other damage remains effective: "+source);
        }
        mob.fallDistance=7;
        PhasingEntities.apply(owner,List.of(mob),.05);
        PhasingEntities.tick(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(mob));
        h.assertTrue(mob.fallDistance==7,"Activation and ticking retain falling distance");
        mob.fallDistance=0;
        mob.setDeltaMovement(Vec3.ZERO);owner.push(mob);
        h.assertTrue(mob.getDeltaMovement().equals(Vec3.ZERO),"No entity push");
        PathAbilityMovement.support(owner,List.of(mob),2,0);
        y=mob.getY();mob.move(MoverType.SELF,new Vec3(0,-1,0));
        h.assertTrue(Math.abs(mob.getY()-y)<.001,"Support still catches phased entity");
        mob.setShiftKeyDown(true);mob.move(MoverType.SELF,new Vec3(0,-.5,0));
        h.assertTrue(mob.getY()<y-.4,"Releasing support resumes falling");
        h.runAfterDelay(22,() -> {
            h.assertTrue(!PhasingEntities.active(mob),"Default duration expires after one second");
            mob.setPos(Vec3.atBottomCenterOf(pos));mob.move(MoverType.SELF,new Vec3(0,-.5,0));
            h.assertTrue(Math.abs(mob.getY()-pos.getY())<.001,"Floor collision restored");
            mob.invulnerableTime=0;float before=mob.getHealth();mob.hurt(mob.damageSources().inWall(),1);
            h.assertTrue(mob.getHealth()<before,"Wall damage restored after expiry");
            h.succeed();
        });
    }
}
