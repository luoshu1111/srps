package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.blay09.mods.waystones.api.*;
import net.luoshu.srps.neoforge.system.path.content.TeleportEntities;
import net.luoshu.srps.neoforge.system.path.content.WaystoneDestinations;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityExecution;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("srps_waystones")
@PrefixGameTestTemplate(false)
public final class WaystoneTeleportGameTests {
    @GameTest(template="empty")
    public static void activatedDestinationsAreFreeAndRevalidated(GameTestHelper h) {
        h.assertTrue(net.neoforged.fml.ModList.get().isLoaded("waystones"),"waystones_integration_test_requires_mod");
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
        var path=net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE;
        net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards.unlock(player,path);
        net.luoshu.srps.neoforge.system.path.general.data.PathData.setLevel(player,path,100);
        net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager.select(player,path);
        var definition=(net.luoshu.srps.neoforge.system.path.content.TeleportNode)net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.TELEPORT.definition();
        var node=definition.configure(new net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Node("teleport",net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.TELEPORT,0,0),Optional.of(stone.getWaystoneUid()));
        var graph=new net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Graph(List.of(node),List.of(new net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Edge("root.0","teleport")));
        var trigger=net.luoshu.srps.neoforge.registry.SrpsTriggers.BLOCK_INTERACT;
        var rules=Collections.nCopies(5,new net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule(trigger,List.of()));
        net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuits.applyPreset(player,path,graph,rules);
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,3,1))));
        PathAbilityExecution.triggerBlock(player,trigger,h.absolutePos(new BlockPos(2,2,2)));
        h.assertTrue(player.position().distanceToSqr(destination.pos())<.001,"selected_waystone_overrides_upstream_position");
        h.assertTrue(!definition.consumes(node,"srps.parameter.position"),"selected_waystone_does_not_consume_upstream_position");
        WaystonesAPI.deactivateWaystone(player,stone);
        var before=player.position();player.fallDistance=5;
        PathAbilityExecution.triggerBlock(player,trigger,h.absolutePos(new BlockPos(2,2,2)));
        h.assertTrue(player.position().equals(before) && player.fallDistance==5,"invalid_selected_waystone_does_not_fall_back");
        h.assertTrue(WaystoneDestinations.resolve(player,stone.getWaystoneUid())==null,"deactivated_waystone_rejected_at_execution");
        h.succeed();
    }
    }
}
