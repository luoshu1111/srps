package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import net.luoshu.srps.neoforge.item.PathAccessory;
import java.util.*;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityEvents;
import net.luoshu.srps.neoforge.system.path.content.ResizeNode;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;
import net.luoshu.srps.neoforge.system.path.elation.EntityResize;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("srps_elation")
@PrefixGameTestTemplate(false)
public final class ElationGameTests {
    @GameTest(template="empty")
    public static void playingCardChangesOnlyEquippedFees(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"ElationCard"));
        var path=SrpsPaths.ELATION;
        PathRewards.unlock(player,path);
        PathData.setLevel(player,path,20);
        MainPathManager.select(player,path);
        var card=PathAccessory.ELATION_PLAYING_CARD.get();
        h.assertTrue(!card.pointUnlock && card.maxTier==1 && !card.canPurchaseTo(player,1),"card_requires_item");
        player.getInventory().setItem(0,card.getDefaultInstance());
        player.getInventory().tick();
        var node=new PathAbilityDesign.Node("explosion",SrpsAbilityNodes.EXPLOSION,0,0).withActionTier(5);
        var graph=new PathAbilityDesign.Graph(List.of(node),List.of(new PathAbilityDesign.Edge("root.0",node.id())));
        player.setData(SrpsPathData.ABILITY_DESIGNS,PathAbilityDesign.EMPTY.with(path,graph));
        double before=PathAbilityCircuits.remaining(player,path,node.id());
        h.assertTrue(card.progress(player).tier()==1 && PathAbilityCircuits.nodeCost(graph,node,PathNodePricing.forPlayer(player,path))==11,
            "collecting_card_keeps_midpoint_fee");
        card.equip(player,0);
        var pricing=PathNodePricing.forPlayer(player,path);
        h.assertTrue(PathAbilityCircuits.nodeCost(graph,node,pricing)==8 && PathAbilityCircuits.nodeCost(graph,node.withActionTier(1),pricing)==8
            && PathAbilityCircuits.remaining(player,path,node.id())==before+3,"equipped_card_uses_third_of_range");
        h.assertTrue(!PathNodePricing.forPlayer(player,SrpsPaths.TRAILBLAZE).playingCard(),"card_only_affects_elation");
        PathAccessory.choose(player,0,path,PathAccessory.EMPTY);
        h.assertTrue(PathAbilityCircuits.remaining(player,path,node.id())==before && PathAbilityCircuits.graph(player,path).equals(graph),
            "removing_card_restores_midpoint_and_preserves_graph");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void resizeSelfUsesDefaultDurationAndScalesReach(GameTestHelper h) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "ResizeSelf"));
        var pos = h.absolutePos(new BlockPos(2, 4, 2));
        player.setPos(Vec3.atCenterOf(pos));
        var path = SrpsPaths.ELATION;
        PathRewards.unlock(player, path);
        PathData.setLevel(player, path, 100);
        MainPathManager.select(player, path);
        TeleportGameTests.unlockNodes(player, SrpsAbilityNodes.SELF, SrpsAbilityNodes.RESIZE);
        var nodes = List.of(new PathAbilityDesign.Node("self", SrpsAbilityNodes.SELF, 0, 0),
            new PathAbilityDesign.Node("resize", SrpsAbilityNodes.RESIZE, 0, 0));
        var rules = new ArrayList<>(Collections.nCopies(5, PathAbilityRule.DEFAULT));
        rules.set(0, new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT, List.of()));
        PathAbilityCircuits.applyPreset(player, path, new PathAbilityDesign.Graph(nodes, List.of(
            new PathAbilityDesign.Edge("root.0", "self"), new PathAbilityDesign.Edge("self", "resize"))), rules);
        double reach = player.entityInteractionRange(), blockReach = player.blockInteractionRange();
        double attack = player.getAttributeValue(Attributes.ATTACK_DAMAGE), speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        double width = player.getBbWidth(), height = player.getBbHeight();
        PathAbilityExecution.triggerBlock(player, SrpsTriggers.BLOCK_INTERACT, pos);
        var change = player.getData(SrpsPathData.RESIZE);
        double factor = change.factor();
        h.assertTrue(java.util.stream.IntStream.rangeClosed(1, 10).anyMatch(t -> close(factor, Math.pow(1.15, t))), "resize_grow_tier");
        h.assertTrue(change.expires() == h.getLevel().getGameTime() + 200, "resize_default_ten_seconds");
        h.assertTrue(close(player.entityInteractionRange(), reach * factor) && close(player.blockInteractionRange(), blockReach * factor), "resize_reach");
        h.assertTrue(close(player.getAttributeValue(Attributes.ATTACK_DAMAGE), attack * factor)
            && close(player.getAttributeValue(Attributes.MOVEMENT_SPEED), speed * factor), "resize_attack_and_speed");
        h.assertTrue(close(player.getBoundingBox().getXsize(), width * factor) && close(player.getBoundingBox().getYsize(), height * factor), "resize_player_hitbox");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void resizeReplacesAndExpiresOnDifferentEntities(GameTestHelper h) {
        var owner = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "ResizeTargets"));
        var mob = h.spawn(EntityType.ZOMBIE, new BlockPos(2, 4, 2));
        mob.setNoAi(true);
        var cart = h.spawn(EntityType.MINECART, new BlockPos(4, 4, 2));
        var targets = List.<net.minecraft.world.entity.Entity>of(mob, cart);
        double mobWidth = mob.getBbWidth(), cartWidth = cart.getBbWidth(), attack = mob.getAttributeValue(Attributes.ATTACK_DAMAGE);
        EntityResize.apply(owner, targets, 1.15, 10);
        double factor = new ResizeNode.Settings(true, 10).factor();
        h.assertTrue(EntityResize.apply(owner, targets, factor, .5).equals(targets), "resize_returns_affected_entities");
        h.assertTrue(close(mob.getBoundingBox().getXsize(), mobWidth * factor)
            && close(cart.getBoundingBox().getXsize(), cartWidth * factor)
            && close(mob.getAttributeValue(Attributes.ATTACK_DAMAGE), attack * factor), "resize_replaces_previous_factor");
        h.assertTrue(EntityResize.apply(owner, targets, 1.15, 0).isEmpty(), "resize_zero_duration_does_not_replace");
        h.runAfterDelay(12, () -> {
            h.assertTrue(close(mob.getBoundingBox().getXsize(), mobWidth) && close(cart.getBoundingBox().getXsize(), cartWidth)
                && close(mob.getAttributeValue(Attributes.ATTACK_DAMAGE), attack), "resize_restores_both_entities");
            h.succeed();
        });
    }
    private static boolean close(double actual, double expected) { return Math.abs(actual - expected) < 1e-5; }

    @GameTest(template="empty", timeoutTicks=230)
    public static void defaultTransfigureLastsThroughResize(GameTestHelper h) {
        checkTransfiguredBlockDuration(h, false);
    }

    @GameTest(template="empty", timeoutTicks=1030)
    public static void fivefoldResizeLastsFiftySeconds(GameTestHelper h) {
        checkTransfiguredBlockDuration(h, true);
    }

    private static void checkTransfiguredBlockDuration(GameTestHelper h, boolean fivefold) {
        var level = h.getLevel();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ResizeTerrain"));
        var pos = h.absolutePos(new BlockPos(2, 4, 2));
        player.setPos(Vec3.atCenterOf(pos.east(5)));
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(pos, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        var path = SrpsPaths.ELATION;
        PathRewards.unlock(player, path);
        PathData.setLevel(player, path, 100);
        MainPathManager.select(player, path);
        TeleportGameTests.unlockNodes(player, SrpsAbilityNodes.TRANSFIGURE, SrpsAbilityNodes.CONSTANT, SrpsAbilityNodes.RESIZE);
        var nodes = new ArrayList<PathAbilityDesign.Node>();
        var edges = new ArrayList<PathAbilityDesign.Edge>();
        nodes.add(new PathAbilityDesign.Node("block", SrpsAbilityNodes.TRANSFIGURE, 0, 0));
        edges.add(new PathAbilityDesign.Edge("root.0", "block"));
        if (fivefold) {
            nodes.add(new PathAbilityDesign.Node("five", SrpsAbilityNodes.CONSTANT, 0, 0, 4));
            edges.add(new PathAbilityDesign.Edge("block", "five"));
        }
        nodes.add(new PathAbilityDesign.Node("resize", SrpsAbilityNodes.RESIZE, 0, 0));
        edges.add(new PathAbilityDesign.Edge(fivefold ? "five" : "block", "resize"));
        var rules = new ArrayList<>(Collections.nCopies(5, PathAbilityRule.DEFAULT));
        rules.set(0, new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT, List.of()));
        PathAbilityCircuits.applyPreset(player, path, new PathAbilityDesign.Graph(nodes, edges), rules);
        if (fivefold) player.getRandom().setSeed(3);
        PathAbilityExecution.triggerBlock(player, SrpsTriggers.BLOCK_INTERACT, pos);
        var block = level.getEntitiesOfClass(TransfiguredBlockEntity.class, new net.minecraft.world.phys.AABB(pos)).getFirst();
        float scale = block.resizeScale();
        h.assertTrue(scale > 1, "resize_graph_applied");
        Runnable stillResized = () -> h.assertTrue(block.isAlive() && level.getBlockState(pos).isAir()
            && close(block.getBoundingBox().getYsize(), scale), "resize_graph_keeps_physical_block");
        h.runAfterDelay(21, stillResized);
        int durationTicks = fivefold ? 1000 : 200;
        h.assertTrue(block.getData(SrpsPathData.RESIZE).expires() == level.getGameTime() + durationTicks,
            "resize_graph_duration_matches_input");
        h.runAfterDelay(durationTicks - 1, stillResized);
        h.runAfterDelay(durationTicks + 1, () -> {
            h.assertTrue(block.isRemoved() && level.getBlockState(pos).is(Blocks.GOLD_BLOCK), "resize_graph_restores_block");
            h.succeed();
        });
    }

    @GameTest(template="empty", timeoutTicks=230)
    public static void resizeDurationOnTransfiguredDoor(GameTestHelper h) {
        var level = h.getLevel();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ResizeDoor"));
        var pos = h.absolutePos(new BlockPos(2, 4, 2));
        player.setPos(Vec3.atCenterOf(pos.east(4)));
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        var door = Blocks.OAK_DOOR.defaultBlockState();
        level.setBlock(pos, door, 18);
        level.setBlock(pos.above(), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
            net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 18);
        var root = TransfiguredBlocks.create(player, pos, 20);
        h.assertTrue(root != null, "resize_door_transfigured");
        root.setNoGravity(true);
        var part = level.getEntitiesOfClass(TransfiguredBlockEntity.class, root.getBoundingBox().inflate(1),
            TransfiguredBlockEntity::follower).getFirst();
        double height = root.getBoundingBox().getYsize();
        var path = SrpsPaths.ELATION;
        PathRewards.unlock(player, path);
        PathData.setLevel(player, path, 100);
        MainPathManager.select(player, path);
        TeleportGameTests.unlockNodes(player, SrpsAbilityNodes.RESIZE, SrpsAbilityNodes.SELF, SrpsAbilityNodes.READ);
        var nodes = List.of(new PathAbilityDesign.Node("door", SrpsAbilityNodes.RESIZE, 0, 0),
            new PathAbilityDesign.Node("value", SrpsAbilityNodes.READ, 0, 0,1),
            new PathAbilityDesign.Node("self", SrpsAbilityNodes.SELF, 0, 0),
            new PathAbilityDesign.Node("player", SrpsAbilityNodes.RESIZE, 0, 0));
        var rules = new ArrayList<>(Collections.nCopies(5, PathAbilityRule.DEFAULT));
        rules.set(0, new PathAbilityRule(SrpsTriggers.HIT, List.of()));
        PathAbilityCircuits.applyPreset(player, path, new PathAbilityDesign.Graph(nodes, List.of(
            new PathAbilityDesign.Edge("root.0", "door"), new PathAbilityDesign.Edge("root.0", "value"),
            new PathAbilityDesign.Edge("value", "self"), new PathAbilityDesign.Edge("self", "player"))), rules);
        long now = level.getGameTime();
        player.setHealth(.5f);
        PathAbilityExecution.trigger(player, SrpsTriggers.HIT, part, .5);
        float scale = root.resizeScale();
        h.assertTrue(scale > 1 && close(root.getBoundingBox().getYsize(), height * scale), "resize_door_and_collision");
        h.assertTrue(root.getData(SrpsPathData.RESIZE).expires() == now + 200, "resize_hit_default_200_ticks");
        h.assertTrue(player.getData(SrpsPathData.RESIZE).expires() == now + 100, "resize_half_duration_is_five_seconds");
        h.runAfterDelay(199, () -> h.assertTrue(root.resizeScale() == scale && part.resizeScale() == scale
            && close(part.getY() - root.getY(), scale), "resize_both_halves_until_expiry"));
        h.runAfterDelay(201, () -> {
            h.assertTrue(root.isAlive() && root.resizeScale() == 1 && close(root.getBoundingBox().getYsize(), height),
                "resize_door_recovers_while_still_transfigured");
            h.succeed();
        });
    }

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
            var nodes=List.of(new PathAbilityDesign.Node("duration",SrpsAbilityNodes.CONSTANT,0,0),
                new PathAbilityDesign.Node("self",SrpsAbilityNodes.SELF,0,0),
                new PathAbilityDesign.Node("block",SrpsAbilityNodes.ENTITY_BLOCK,0,0),
                new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0));
            var baseUnlocks=nodes.stream().map(node -> PathNodeUnlocks.plan(node.kind()).branches().getFirst().id())
                .collect(java.util.stream.Collectors.toSet());
            player.setData(SrpsPathData.NODE_UNLOCKS,baseUnlocks);
            var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
            rules.set(0,new PathAbilityRule(SrpsTriggers.ENTITY_DEATH,List.of()));
            PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,List.of(
                new PathAbilityDesign.Edge("root.0","duration"),new PathAbilityDesign.Edge("duration","self"),new PathAbilityDesign.Edge("self","block"),
                new PathAbilityDesign.Edge("block","transfigure"))),rules);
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
            player.getRandom().setSeed(5);
            victim.hurt(victim.damageSources().genericKill(),Float.MAX_VALUE);
            h.assertTrue(level.getBlockState(pos).isAir(),"real_death_at_radius_boundary_runs_elation_graph");
            var block=level.getEntitiesOfClass(TransfiguredBlockEntity.class,new net.minecraft.world.phys.AABB(pos)).getFirst();
            long remaining=block.getPersistentData().getCompound("srps:transfigure").getLong("remaining");
            h.assertTrue(remaining>20 && remaining<=100 && remaining%20==0,"base_only_random_duration_reaches_transfigure");
            h.assertTrue(PathNodeUnlocks.owned(player).equals(baseUnlocks)
                && PathAbilityCircuits.graph(player,path).nodes().equals(nodes),"random_execution_preserves_build_and_unlocks");
            h.succeed();
        } finally {player.discard();}
    }
}
