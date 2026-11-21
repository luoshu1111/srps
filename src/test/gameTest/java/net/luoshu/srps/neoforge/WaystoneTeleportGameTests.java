package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.blay09.mods.waystones.api.*;
import net.luoshu.srps.neoforge.system.path.content.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.neoforged.fml.ModList;

@GameTestHolder("srps_waystones")
@PrefixGameTestTemplate(false)
public final class WaystoneTeleportGameTests {
    @GameTest(template="empty")
    public static void activatedDestinationsAreFreeAndRevalidated(GameTestHelper h) {
        h.assertTrue(ModList.get().isLoaded("waystones"),"waystones_integration_test_requires_mod");
        Integration.run(h);
    }
    private static final class Integration {
    static void run(GameTestHelper h) {
        var player=TeleportGameTests.player(h,"WaystoneCheck");
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,3,1))));
        var pos=h.absolutePos(new BlockPos(4,3,4));
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)h.getLevel().setBlock(pos.offset(x,-1,z),Blocks.STONE.defaultBlockState(),3);
        var stone=WaystonesAPI.placeWaystone(h.getLevel(),pos,WaystoneStyles.DEFAULT).orElseThrow();
        h.assertTrue(WaystoneDestinations.resolve(player,stone.getWaystoneUid())==null,"unactivated_waystone_not_accessible");
        WaystonesAPI.activateWaystone(player,stone);
        h.assertTrue(WaystoneDestinations.available(player).stream().anyMatch(value -> value.id().equals(stone.getWaystoneUid())),"activated_waystone_in_choices");
        var destination=WaystoneDestinations.resolve(player,stone.getWaystoneUid());
        h.assertTrue(destination!=null,"activated_waystone_resolves_safe_position");
        var result=TeleportEntities.apply(player,PathAbilityExecution.Frame.empty().withTargets(List.of(player)),destination);
        h.assertTrue(result!=null && player.position().distanceToSqr(destination.pos())<.001,"waystone_teleport_works_at_zero_experience");
        h.assertTrue(player.totalExperience==0 && player.experienceLevel==0 && player.experienceProgress==0,"waystone_teleport_keeps_zero_experience");
        var path=SrpsPaths.TRAILBLAZE;
        PathRewards.unlock(player,path);
        PathData.setLevel(player,path,100);
        MainPathManager.select(player,path);
        var definition=(TeleportNode)SrpsAbilityNodes.TELEPORT.definition();
        var node=definition.configure(new PathAbilityDesign.Node("teleport",SrpsAbilityNodes.TELEPORT,0,0),TeleportNode.Destination.waystone(stone.getWaystoneUid()));
        var graph=new PathAbilityDesign.Graph(List.of(node),List.of(new PathAbilityDesign.Edge("root.0","teleport")));
        var trigger=SrpsTriggers.BLOCK_INTERACT;
        var rules=Collections.nCopies(5,new PathAbilityRule(trigger,List.of()));
        TeleportGameTests.unlockNodes(player,SrpsAbilityNodes.TELEPORT,SrpsAbilityNodes.RANGE);
        PathAbilityCircuits.applyPreset(player,path,graph,rules);
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,3,1))));
        PathAbilityExecution.triggerBlock(player,trigger,h.absolutePos(new BlockPos(2,2,2)));
        h.assertTrue(player.position().distanceToSqr(destination.pos())<.001,"selected_waystone_overrides_upstream_position");
        h.assertTrue(!definition.consumes(node,"srps.parameter.position"),"selected_waystone_does_not_consume_upstream_position");
        var relativeSource=new BlockPos(4,19,4);
        var source=h.absolutePos(relativeSource);
        var targets=new ArrayList<Entity>();
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++) {
            var cell=source.offset(x,0,z);
            h.getLevel().setBlock(cell,Blocks.STONE.defaultBlockState(),3);
            targets.add(Objects.requireNonNull(TransfiguredBlocks.create(player,cell,30)));
        }
        targets.add(h.spawn(EntityType.PIG,relativeSource.above()));
        var protectedPig=h.spawn(EntityType.PIG,relativeSource.above(2));
        protectedPig.setInvulnerable(true);
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.RANGE,0,0)
            .withRange(new PathAbilityDesign.RangeSettings(8,false,true));
        var batch=new PathAbilityDesign.Graph(List.of(range,node),List.of(
            new PathAbilityDesign.Edge("root.0","range"),new PathAbilityDesign.Edge("range","teleport")));
        PathAbilityCircuits.applyPreset(player,path,batch,rules);
        PathAbilityExecution.triggerBlock(player,trigger,source);
        long arrived=targets.stream().filter(target -> target.position().distanceToSqr(destination.pos())<64).count();
        h.assertTrue(arrived==targets.size(),"range_teleports_every_transfigured_block_and_mob_to_waystone:"+arrived+"/"+targets.size());
        h.assertTrue(targets.stream().map(Entity::blockPosition).distinct().count()==targets.size(),"batch_waystone_landings_are_distinct");
        h.assertTrue(protectedPig.blockPosition().equals(source.above(2)),"batch_skips_protected_target");
        PathAbilityCircuits.applyPreset(player,path,graph,rules);
        WaystonesAPI.deactivateWaystone(player,stone);
        var before=player.position();player.fallDistance=5;
        PathAbilityExecution.triggerBlock(player,trigger,h.absolutePos(new BlockPos(2,2,2)));
        h.assertTrue(player.position().equals(before) && player.fallDistance==5,"invalid_selected_waystone_does_not_fall_back");
        h.assertTrue(WaystoneDestinations.resolve(player,stone.getWaystoneUid())==null,"deactivated_waystone_rejected_at_execution");
        h.succeed();
    }
    }
}
