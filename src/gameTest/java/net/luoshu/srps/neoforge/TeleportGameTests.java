package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.content.TeleportEntities;
import net.luoshu.srps.neoforge.system.path.content.TeleportNode;
import net.luoshu.srps.neoforge.system.path.content.WaystoneDestinations;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("srps_teleport")
@PrefixGameTestTemplate(false)
public final class TeleportGameTests {
    static net.minecraft.server.level.ServerPlayer player(GameTestHelper h,String name) {
        var player=new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),name),net.minecraft.server.level.ClientInformation.createDefault());
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),
            connection,player,net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet,net.minecraft.network.PacketSendListener listener) {}
        };
        return player;
    }
    @GameTest(template="empty")
    public static void teleportKeepsExperienceAndProvidesPosition(GameTestHelper h) {
        var player=player(h,"TeleportCheck");
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,3,1))));
        player.giveExperiencePoints(73);
        int total=player.totalExperience,level=player.experienceLevel;float progress=player.experienceProgress;
        var pos=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3,3,3)));
        var input=PathAbilityExecution.Frame.empty().withTargets(List.of(player));
        var result=TeleportEntities.apply(player,input,new PathPositionParameter(pos,Optional.empty()));
        h.assertTrue(result!=null && player.position().distanceToSqr(pos)<.001,"teleport_reaches_destination");
        h.assertTrue(result.position().pos().equals(player.position()) && result.position().dimension().orElseThrow().equals(h.getLevel().dimension()),"teleport_provides_arrival_dimension");
        h.assertTrue(player.totalExperience==total && player.experienceLevel==level && player.experienceProgress==progress,"teleport_never_spends_experience");
        h.assertTrue(TeleportEntities.apply(player,input,null)!=null,"missing_destination_defaults_to_entity_position");
        h.assertTrue(TeleportEntities.apply(player,PathAbilityExecution.Frame.empty(),new PathPositionParameter(pos,Optional.empty()))!=null,"missing_entities_defaults_to_self");
        var blocked=h.absolutePos(new BlockPos(4,3,4));h.getLevel().setBlock(blocked,Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(TeleportEntities.apply(player,input,new PathPositionParameter(Vec3.atBottomCenterOf(blocked),Optional.empty()))==null,"solid_destination_rejected");
        h.assertTrue(WaystoneDestinations.resolve(player,UUID.randomUUID())==null,"unknown_waystone_rejected");
        net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);
        net.luoshu.srps.neoforge.system.path.general.data.PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);
        net.luoshu.srps.neoforge.system.path.general.data.PathData.setImaginaryEnergy(player,100);
        net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager.select(player,SrpsPaths.TRAILBLAZE);
        var definition=(TeleportNode)SrpsAbilityNodes.TELEPORT.definition();
        var teleport=new PathAbilityDesign.Node("teleport",SrpsAbilityNodes.TELEPORT,0,0);
        var graph=new PathAbilityDesign.Graph(List.of(teleport),List.of(new PathAbilityDesign.Edge("root.0","teleport")));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
        rules.set(0,new PathAbilityRule(net.luoshu.srps.neoforge.registry.SrpsTriggers.BLOCK_INTERACT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,graph,rules);
        h.assertTrue(PathAbilityCircuits.canConnect(player,SrpsPaths.TRAILBLAZE,"root.1",teleport),"teleport_connects_without_parameters");
        h.assertTrue(definition.requirements(teleport,new PathNodeFlow(),net.luoshu.srps.neoforge.registry.SrpsTriggers.HIT,true,false).stream()
            .filter(requirement -> !requirement.label().equals("srps.parameter.flow")).allMatch(PathGraphNode.Requirement::optional),"entity_and_position_requirements_optional");
        var before=player.position();
        rules.set(0,new PathAbilityRule(net.luoshu.srps.neoforge.registry.SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,graph,rules);
        player.fallDistance=5;
        PathAbilityExecution.trigger(player,net.luoshu.srps.neoforge.registry.SrpsTriggers.HIT,null,1);
        h.assertTrue(player.position().equals(before) && player.fallDistance==0,"no_parameters_executes_at_self_position");
        rules.set(0,new PathAbilityRule(net.luoshu.srps.neoforge.registry.SrpsTriggers.BLOCK_INTERACT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,graph,rules);
        var override=h.absolutePos(new BlockPos(2,2,2));
        PathAbilityExecution.triggerBlock(player,net.luoshu.srps.neoforge.registry.SrpsTriggers.BLOCK_INTERACT,override);
        h.assertTrue(player.position().distanceToSqr(Vec3.atCenterOf(override))<.001,"upstream_position_overrides_default_without_entity_input:"+player.getData(net.luoshu.srps.neoforge.registry.SrpsPathData.CIRCUIT_STATE).status()+":"+player.position()+":"+Vec3.atCenterOf(override));
        h.succeed();
    }
    @GameTest(template="empty")
    public static void arrowHitTeleportsShooterToTarget(GameTestHelper h) {
        var player=player(h,"ArrowTeleport");
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,2,1))));
        var path=SrpsPaths.TRAILBLAZE;
        net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards.unlock(player,path);
        net.luoshu.srps.neoforge.system.path.general.data.PathData.setLevel(player,path,100);
        net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager.select(player,path);
        var nodes=List.of(new PathAbilityDesign.Node("other",SrpsAbilityNodes.OTHER,0,0),
            new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0),
            new PathAbilityDesign.Node("self",SrpsAbilityNodes.SELF,0,0),new PathAbilityDesign.Node("teleport",SrpsAbilityNodes.TELEPORT,0,0));
        var edges=List.of(new PathAbilityDesign.Edge("root.0","other"),new PathAbilityDesign.Edge("other","position"),
            new PathAbilityDesign.Edge("position","self"),new PathAbilityDesign.Edge("self","teleport"));
        PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,edges),Collections.nCopies(5,
            new PathAbilityRule(net.luoshu.srps.neoforge.registry.SrpsTriggers.HIT,List.of())));
        var pig=h.spawn(EntityType.PIG,new BlockPos(3,2,3));pig.setNoAi(true);
        var destination=pig.position();
        var arrow=EntityType.ARROW.create(h.getLevel());arrow.setOwner(player);
        pig.hurt(h.getLevel().damageSources().arrow(arrow,player),1);
        h.assertTrue(player.position().distanceToSqr(destination)<.001,"arrow_hit_teleports_shooter_to_target:"+player.getData(net.luoshu.srps.neoforge.registry.SrpsPathData.CIRCUIT_STATE).status());
        h.succeed();
    }
    @GameTest(template="empty")
    public static void parametersRoundTripAndCrossDimension(GameTestHelper h) {
        var definition=(TeleportNode)SrpsAbilityNodes.TELEPORT.definition();
        var node=new PathAbilityDesign.Node("teleport",SrpsAbilityNodes.TELEPORT,0,0);
        var id=UUID.randomUUID();node=definition.configure(node,Optional.of(id));
        var encoded=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,node).getOrThrow();
        var restored=PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow();
        h.assertTrue(definition.parameters(restored).equals(Optional.of(id)) && restored.configuration().exclusivePath()==SrpsPaths.TRAILBLAZE,"waystone_identity_and_exclusive_path_round_trip");
        h.assertTrue(definition.provided(restored).equals(List.of("srps.parameter.position")),"teleport_outputs_position");
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"TeleportDimension"));
        var pig=h.spawn(EntityType.PIG,new BlockPos(2,3,2));
        var destination=h.getLevel().getServer().getLevel(Level.NETHER);
        var pos=new Vec3(0.5,120,0.5);
        for(int y=120;y<123;y++)destination.setBlock(new BlockPos(0,y,0),Blocks.AIR.defaultBlockState(),3);
        var result=TeleportEntities.apply(player,PathAbilityExecution.Frame.empty().withTargets(List.of(pig)),new PathPositionParameter(pos,Optional.empty(),Optional.of(Level.NETHER)));
        h.assertTrue(result!=null && result.targets().getFirst().level()==destination && result.position().dimension().orElseThrow().equals(Level.NETHER),"cross_dimension_replaces_entity_and_provides_dimension");
        result.targets().getFirst().discard();h.succeed();
    }
}
