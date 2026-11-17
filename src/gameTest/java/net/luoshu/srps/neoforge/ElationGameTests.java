package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("srps_elation")
@PrefixGameTestTemplate(false)
public final class ElationGameTests {
    @GameTest(template="empty")
    public static void nearbyDeathTransfiguresWithBoundaryAndRecursionGuards(GameTestHelper h) {
        var level=h.getLevel();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ElationCheck"));
        var pos=h.absolutePos(new BlockPos(3,2,3));
        player.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
        player.setNoGravity(true);level.addNewPlayer(player);
        try {
            var path=SrpsPaths.ELATION;
            PathRewards.unlock(player,path);PathData.setLevel(player,path,100);MainPathManager.select(player,path);
            var nodes=List.of(new PathAbilityDesign.Node("block",SrpsAbilityNodes.ENTITY_BLOCK,0,0),
                new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0));
            var rules=new java.util.ArrayList<>(java.util.Collections.nCopies(5,PathAbilityRule.DEFAULT));
            rules.set(0,new PathAbilityRule(SrpsTriggers.ENTITY_DEATH,List.of()));
            PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,List.of(
                new PathAbilityDesign.Edge("root.0","block"),new PathAbilityDesign.Edge("block","transfigure"))),rules);
            level.setBlock(pos,Blocks.STONE.defaultBlockState(),3);
            var victim=EntityType.PIG.create(level);
            victim.setPos(player.position().add(16.01,0,0));level.addFreshEntity(victim);
            BuiltinAbilityEvents.death(new LivingDeathEvent(victim,victim.damageSources().genericKill()));
            h.assertTrue(level.getBlockState(pos).is(Blocks.STONE),"outside_radius_ignored");
            victim.setPos(player.position().add(16,0,0));
            var canceled=new LivingDeathEvent(victim,victim.damageSources().genericKill());canceled.setCanceled(true);
            BuiltinAbilityEvents.death(canceled);
            h.assertTrue(level.getBlockState(pos).is(Blocks.STONE),"canceled_death_ignored");
            PathAbilityEffects.secondary(() -> BuiltinAbilityEvents.death(new LivingDeathEvent(victim,victim.damageSources().genericKill())));
            h.assertTrue(level.getBlockState(pos).is(Blocks.STONE),"secondary_death_ignored");
            victim.hurt(victim.damageSources().genericKill(),Float.MAX_VALUE);
            h.assertTrue(level.getBlockState(pos).isAir(),"real_death_at_radius_boundary_runs_elation_graph");
            h.succeed();
        } finally {player.discard();}
    }
}
