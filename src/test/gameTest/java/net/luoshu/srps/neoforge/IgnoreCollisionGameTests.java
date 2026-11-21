package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import net.luoshu.srps.neoforge.network.PathMovementSync;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.network.*;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@GameTestHolder("srps_phase")
@PrefixGameTestTemplate(false)
public final class IgnoreCollisionGameTests {
    @GameTest(template="empty")
    public static void cleanupFollowsPhaseOwnerAndPath(GameTestHelper h) {
        var owner=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"PhaseOwner"));
        var other=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"OtherOwner"));
        var first=h.spawn(EntityType.PIG,new BlockPos(1,4,1));
        var child=h.spawn(EntityType.PIG,new BlockPos(2,4,1));
        var page=h.spawn(EntityType.PIG,new BlockPos(3,4,1));
        PhasingEntities.apply(owner,List.of(first),5,SrpsPaths.PRESERVATION);
        PhasingEntities.inherit(first,child);
        PhasingEntities.apply(owner,List.of(page),5,null);
        PhasingEntities.apply(other,List.of(first),5,SrpsPaths.PRESERVATION);
        PhasingEntities.clear(owner,false,SrpsPaths.TRAILBLAZE);
        h.assertTrue(PhasingEntities.active(child),"unrelated_path_keeps_phase");
        PhasingEntities.clear(owner,false,SrpsPaths.PRESERVATION);
        h.assertTrue(!PhasingEntities.active(child) && PhasingEntities.active(first) && PhasingEntities.active(page),"clear_only_matching_owner_and_path");
        PhasingEntities.apply(owner,List.of(child),5,SrpsPaths.PRESERVATION);
        PhasingEntities.clear(owner,false,SrpsPaths.PRESERVATION);
        h.assertTrue(!PhasingEntities.active(child),"reapplied_phase_can_be_cleared_again");
        PhasingEntities.clear(owner,false);
        PhasingEntities.clear(other,false);
        h.assertTrue(!PhasingEntities.active(first) && !PhasingEntities.active(page),"full_cleanup_includes_reference_page");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void omittedEntityDefaultsToSelf(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"PhaseSelf"));
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,4,2))));
        PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);
        MainPathManager.select(player,SrpsPaths.TRAILBLAZE);
        TeleportGameTests.unlockNodes(player,IGNORE_COLLISION,SUPPORT);
        var nodes=List.of(new PathAbilityDesign.Node("phase",IGNORE_COLLISION,0,0),new PathAbilityDesign.Node("support",SUPPORT,0,0));
        var edges=List.of(new PathAbilityDesign.Edge("root.0","phase"),new PathAbilityDesign.Edge("phase","support"));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,new PathAbilityDesign.Graph(nodes,edges),rules);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(PhasingEntities.active(player),"omitted_entity_defaults_to_self");
        double y=player.getY();player.move(MoverType.SELF,new Vec3(0,-.5,0));
        h.assertTrue(Math.abs(player.getY()-y)<.001,"default_self_is_provided_to_downstream_support");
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
            double floor=pos.getY()-1+block.defaultBlockState().getCollisionShape(h.getLevel(),pos.below()).max(Direction.Axis.Y);
            h.assertTrue(mob.getX()<pos.getX()+1 && Math.abs(mob.getY()-floor)<.001,"Unbreakable wall and floor block sweeping movement: "+block);
        }
        h.getLevel().setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        h.getLevel().setBlock(pos.east(),Blocks.STONE.defaultBlockState(),3);
        h.getLevel().setBlock(pos.east().above(),Blocks.STONE.defaultBlockState(),3);
        mob.setPos(Vec3.atBottomCenterOf(pos));mob.move(MoverType.SELF,new Vec3(3,-2,0));
        h.assertTrue(Math.abs(mob.getY()-pos.getY()+2)<.001 && mob.getX()>pos.getX()+3,"ordinary_stone_still_permits_phasing");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void playerPacketsCrossWallsAndClearOnTeleport(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"PhasePackets"));
        var pos=h.absolutePos(new BlockPos(2,4,2));player.setPos(Vec3.atBottomCenterOf(pos));
        var packets=new ArrayList<Packet<?>>();
        player.connection=new ServerGamePacketListenerImpl(h.getLevel().getServer(),
            new Connection(PacketFlow.SERVERBOUND),player,
            CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(Packet<?> packet) {packets.add(packet);}
        };
        h.getLevel().addNewPlayer(player);
        h.getLevel().setBlock(pos.east(),Blocks.STONE.defaultBlockState(),3);
        h.getLevel().setBlock(pos.east().above(),Blocks.STONE.defaultBlockState(),3);
        PhasingEntities.apply(player,List.of(player),3);
        h.assertTrue(packets.stream().anyMatch(packet -> packet instanceof ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof PathMovementSync.Phase phase && phase.ticks()==60),"explicit_duration_synchronized");
        double destination=player.getX()+1;
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(destination,player.getY(),player.getZ(),false));
        h.assertTrue(Math.abs(player.getX()-destination)<.001,"server_accepts_phased_movement_into_a_wall");
        h.getLevel().setBlock(pos.east().below(),Blocks.BARRIER.defaultBlockState(),3);
        double beforeY=player.getY();
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(player.getX(),beforeY-2,player.getZ(),false));
        h.assertTrue(Math.abs(player.getY()-beforeY)<.001,"server_rejects_vertical_packets_crossing_a_barrier");
        player.connection.teleport(player.getX(),player.getY()+2,player.getZ(),0,0,Set.of());
        h.assertTrue(!PhasingEntities.active(player),"teleport_clears_phase_state");
        h.getLevel().removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);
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
        h.assertTrue(PhasingEntities.apply(owner,List.of(mob),Double.NaN).isEmpty(),"invalid_duration_rejected");
        PathRewards.unlock(owner,SrpsPaths.TRAILBLAZE);PathData.setLevel(owner,SrpsPaths.TRAILBLAZE,100);
        MainPathManager.select(owner,SrpsPaths.TRAILBLAZE);
        TeleportGameTests.unlockNodes(owner,OTHER,IGNORE_COLLISION,DIRECTION,MOTION);
        var nodes=List.of(new PathAbilityDesign.Node("other",OTHER,0,0),new PathAbilityDesign.Node("phase",IGNORE_COLLISION,0,0),
            new PathAbilityDesign.Node("direction",DIRECTION,0,0,3),new PathAbilityDesign.Node("motion",MOTION,0,0));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(owner,SrpsPaths.TRAILBLAZE,new PathAbilityDesign.Graph(nodes,edges),rules);
        PathAbilityExecution.trigger(owner,SrpsTriggers.HIT,mob,1);
        h.assertTrue(PhasingEntities.active(mob) && mob.getDeltaMovement().y>0,"action_passes_affected_entity_downstream");
        h.assertTrue(!mob.noPhysics && !mob.isNoGravity(),"vanilla_gravity_and_rendering_state_remain_intact");
        double x=mob.getX(),y=mob.getY();
        mob.move(MoverType.SELF,new Vec3(1,-.5,0));
        h.assertTrue(Math.abs(mob.getX()-x-1)<.001 && Math.abs(mob.getY()-y+.5)<.001,"passes_through_wall_and_floor");
        float health=mob.getHealth();mob.hurt(mob.damageSources().inWall(),5);mob.hurt(mob.damageSources().cramming(),5);
        h.assertTrue(mob.getHealth()==health,"wall_suffocation_and_entity_cramming_are_prevented");
        for(var source:List.of(mob.damageSources().fall(),mob.damageSources().generic(),mob.damageSources().inFire())) {
            mob.invulnerableTime=0;float before=mob.getHealth();mob.hurt(source,1);
            h.assertTrue(mob.getHealth()<before,"Other damage remains effective: "+source);
        }
        mob.fallDistance=7;
        PhasingEntities.apply(owner,List.of(mob),.05);
        PhasingEntities.tick(new EntityTickEvent.Pre(mob));
        h.assertTrue(mob.fallDistance==7,"activation_and_ticking_retain_falling_distance");
        mob.fallDistance=0;
        mob.setDeltaMovement(Vec3.ZERO);owner.push(mob);
        h.assertTrue(mob.getDeltaMovement().equals(Vec3.ZERO),"no_entity_push");
        PathAbilityMovement.support(owner,List.of(mob),2,0);
        y=mob.getY();mob.move(MoverType.SELF,new Vec3(0,-1,0));
        h.assertTrue(Math.abs(mob.getY()-y)<.001,"support_still_catches_phased_entity");
        mob.setShiftKeyDown(true);mob.move(MoverType.SELF,new Vec3(0,-.5,0));
        h.assertTrue(mob.getY()<y-.4,"releasing_support_resumes_falling");
        h.runAfterDelay(22,() -> {
            h.assertTrue(!PhasingEntities.active(mob),"default_duration_expires_after_one_second");
            mob.setPos(Vec3.atBottomCenterOf(pos));mob.move(MoverType.SELF,new Vec3(0,-.5,0));
            h.assertTrue(Math.abs(mob.getY()-pos.getY())<.001,"floor_collision_restored");
            mob.invulnerableTime=0;float before=mob.getHealth();mob.hurt(mob.damageSources().inWall(),1);
            h.assertTrue(mob.getHealth()<before,"wall_damage_restored_after_expiry");
            h.succeed();
        });
    }
}
