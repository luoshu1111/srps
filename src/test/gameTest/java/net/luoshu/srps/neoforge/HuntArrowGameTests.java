package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.stream.Collectors;
import net.luoshu.srps.neoforge.entity.misc.HuntArrow;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.luoshu.srps.neoforge.system.path.elation.EntityResize;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Node;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("srps_hunt")
@PrefixGameTestTemplate(false)
public final class HuntArrowGameTests {
    private static FakePlayer circuit(GameTestHelper h, PathAbilityRule.Trigger<?> trigger, Node... nodes) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "ArrowCheck"));
        player.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(2, 8, 2))));
        player.setYRot(0);
        player.setXRot(0);
        var path = SrpsPaths.HUNT;
        PathRewards.unlock(player, path);
        PathData.setLevel(player, path, 100);
        MainPathManager.select(player, path);
        PathData.setImaginaryEnergy(player, 200);
        player.setData(SrpsPathData.NODE_UNLOCKS, Arrays.stream(nodes)
            .flatMap(n -> PathNodeUnlocks.plan(n.kind()).branches().stream()).map(PathNodeUnlocks.Branch::id).collect(Collectors.toSet()));
        var edges = new ArrayList<PathAbilityDesign.Edge>();
        String from = "root.0";
        for (var node : nodes) {
            edges.add(new PathAbilityDesign.Edge(from, node.id()));
            from = node.id();
        }
        var rules = new ArrayList<>(Collections.nCopies(5, PathAbilityRule.DEFAULT));
        rules.set(0, new PathAbilityRule(trigger, List.of()));
        PathAbilityCircuits.applyPreset(player, path, new PathAbilityDesign.Graph(List.of(nodes), edges), rules);
        return player;
    }

    private static List<HuntArrow> volley(FakePlayer player, Vec3 center) {
        return player.level().getEntitiesOfClass(HuntArrow.class, new AABB(center, center).inflate(4), a -> a.getOwner() == player);
    }

    @GameTest(template="empty") public static void allTiersAtPosition(GameTestHelper h) {
        int[] counts = {1,2,4,6,10,14,19,24};
        Vec3 center = Vec3.atCenterOf(h.absolutePos(new BlockPos(6, 12, 6)));
        var up = new Node("up", SrpsAbilityNodes.DIRECTION, 0, 0, 3);
        Set<Vec3> lastLayout = Set.of();
        for (int cast = 1; cast <= counts.length + 1; cast++) {
            int tier = Math.min(cast, counts.length);
            var arrow = new Node("arrows", SrpsAbilityNodes.HUNT_ARROW, 0, 0).withActionTier(tier);
            var player = circuit(h, SrpsTriggers.BLOCK_INTERACT, up, arrow);
            PathAbilityExecution.triggerAt(player, SrpsTriggers.BLOCK_INTERACT, null, 1, new PathPositionParameter(center, Optional.empty()));
            var arrows = volley(player, center);
            h.assertTrue(arrows.size() == counts[tier-1], "volley_size_" + tier);
            var layout = arrows.stream().map(HuntArrow::position).collect(Collectors.toSet());
            Vec3 mean = layout.stream().map(p -> p.subtract(center)).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / arrows.size());
            h.assertTrue(mean.length() < 1e-6, "volley_centered_on_input");
            if (tier == counts.length) {
                h.assertTrue(layout.stream().anyMatch(p -> Math.abs(p.x - center.x) > 2), "large_volley_spreads_widely");
                h.assertTrue(!layout.equals(lastLayout), "formation_varies_per_cast");
                lastLayout = layout;
            }
            for (var shot : arrows) {
                var offset = shot.position().subtract(center);
                h.assertTrue(Math.abs(offset.z) < 1e-5 && offset.length() < 3.5, "spawn_plane_at_input");
                h.assertTrue(shot.getDeltaMovement().distanceTo(new Vec3(0,.75,0)) < 1e-6, "default_speed_with_upstream_aim");
                for (var other : arrows) if (other != shot) h.assertTrue(shot.distanceToSqr(other) > .4 * .4, "minimum_arrow_spacing");
                shot.discard();
            }
        }
        h.succeed();
    }

    @GameTest(template="empty") public static void numericLaunchStrength(GameTestHelper h) {
        var arrows = new Node("arrows", SrpsAbilityNodes.HUNT_ARROW, 0, 0).withActionTier(3);
        var two = new Node("two", SrpsAbilityNodes.CONSTANT, 0, 0, 1);
        var missingHealth = new Node("missing", SrpsAbilityNodes.READ, 0, 0, 2);
        assertLaunchSpeed(h, 1.125, 1.5, arrows);
        assertLaunchSpeed(h, 1.5, 1.5, two, arrows);
        assertLaunchSpeed(h, 0, 1.5, missingHealth, arrows);
        assertLaunchSpeed(h, 3.9, 100, arrows);
        h.succeed();
    }

    private static void assertLaunchSpeed(GameTestHelper h, double expected, double hitAmount, Node... nodes) {
        var player = circuit(h, SrpsTriggers.HIT, nodes);
        player.setHealth(player.getMaxHealth());
        PathAbilityExecution.trigger(player, SrpsTriggers.HIT, null, hitAmount);
        Vec3 aim = player.getLookAngle();
        var shots = volley(player, player.getEyePosition().add(aim.scale(.8)));
        h.assertTrue(shots.size() == 4, "strength_keeps_arrow_count");
        for (var shot : shots) {
            h.assertTrue(shot.getDeltaMovement().distanceTo(aim.scale(expected)) < 1e-6, "launch_speed_" + expected);
            shot.discard();
        }
    }

    @GameTest(template="empty") public static void entireVolleyTurnsWithMotion(GameTestHelper h) {
        var arrow = new Node("arrows", SrpsAbilityNodes.HUNT_ARROW, 0, 0).withActionTier(4);
        var up = new Node("up", SrpsAbilityNodes.DIRECTION, 0, 0, 3);
        var motion = new Node("motion", SrpsAbilityNodes.MOTION, 0, 0);
        var player = circuit(h, SrpsTriggers.HIT, arrow, up, motion);
        PathAbilityExecution.trigger(player, SrpsTriggers.HIT, null, 1);
        var center = player.getEyePosition().add(player.getLookAngle().scale(.8));
        var arrows = volley(player, center);
        h.assertTrue(arrows.size() == 6, "all_six_spawn");
        for (var shot : arrows) {
            h.assertTrue(shot.getDeltaMovement().length() > .4, "motion_reaches_every_arrow");
            h.assertTrue(Math.abs(shot.getZ() - center.z) < 1e-5, "default_view_origin");
            for (int tick = 0; tick < 4; tick++) {
                Vec3 previous = shot.position();
                shot.tick();
                Vec3 flown = shot.position().subtract(previous).normalize();
                Vec3 model = Vec3.directionFromRotation(-shot.getXRot(), -shot.getYRot());
                h.assertTrue(model.dot(flown) > .9999, "nose_follows_flight");
                if (tick == 0) h.assertTrue(flown.y > .4 && flown.z > .8, "turn_starts_gradually");
            }
            h.assertTrue(shot.getLookAngle().y > .999, "completes_turn");
            shot.discard();
        }
        h.succeed();
    }

    @GameTest(template="empty") public static void twoHitsIgnoreCooldown(GameTestHelper h) {
        var arrow = new Node("arrows", SrpsAbilityNodes.HUNT_ARROW, 0, 0).withActionTier(2);
        var player = circuit(h, SrpsTriggers.HIT, arrow);
        var center = player.getEyePosition().add(player.getLookAngle().scale(.8));
        var cow = h.spawn(EntityType.COW, new BlockPos(2, 8, 4));
        cow.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(2);
        cow.refreshDimensions();
        cow.setPos(center.add(0, -.6, .65));
        cow.setNoAi(true);
        cow.invulnerableTime = 20;
        float before = cow.getHealth();
        PathAbilityExecution.trigger(player, SrpsTriggers.HIT, cow, 1);
        var arrows = volley(player, center);
        h.assertTrue(arrows.size() == 2, "pair_spawned");
        for (var shot : arrows) {
            for (int tick = 0; tick < 8; tick++) shot.tick();
            h.assertTrue(shot.isAlive(), "arrow_falls_after_impact");
        }
        h.assertTrue(cow.getHealth() == before - 2, "one_damage_per_arrow_during_same_invulnerability_window");
        h.succeed();
    }

    @GameTest(template="empty") public static void resizedArrowDamageAtImpact(GameTestHelper h) {
        var arrow = new Node("arrows", SrpsAbilityNodes.HUNT_ARROW, 0, 0);
        var resize = new Node("resize", SrpsAbilityNodes.RESIZE, 0, 0);
        var player = circuit(h, SrpsTriggers.HIT, arrow, resize);
        Vec3 center = player.getEyePosition().add(player.getLookAngle().scale(.8));
        PathAbilityExecution.trigger(player, SrpsTriggers.HIT, null, 1);
        var shot = volley(player, center).getFirst();
        var cow = h.spawn(EntityType.COW, new BlockPos(2, 8, 4));
        cow.setNoAi(true);
        cow.setPos(center.add(0, -.6, .65));
        float before = cow.getHealth();
        shot.tick();
        h.assertTrue(Math.abs(before - cow.getHealth() - 1.3) < .0001, "first_tier_arrow_damage");

        for (int tier = 9; tier <= 10; tier++) {
            EntityResize.apply(player, List.of(shot), Math.pow(EntityResize.GROWTH_PER_TIER, tier), 1);
            shot.setPos(center);
            shot.redirect(player, player.getLookAngle().scale(.75));
            before = cow.getHealth();
            shot.tick();
            h.assertTrue(Math.abs(before - cow.getHealth() - (1 + 0.3 * tier)) < .0001, "high_tier_arrow_damage_" + tier);
        }

        EntityResize.apply(player, List.of(shot), .85, 1);
        shot.setPos(center);
        shot.redirect(player, player.getLookAngle().scale(.75));
        before = cow.getHealth();
        shot.tick();
        h.assertTrue(cow.getHealth() == before - 1, "shrunken_relaunched_arrow_base_damage");
        h.succeed();
    }

    @GameTest(template="empty") public static void groundedArrowCanBeRelaunchedThreeTimes(GameTestHelper h) {
        var arrowNode = new Node("arrows", SrpsAbilityNodes.HUNT_ARROW, 0, 0);
        var down = new Node("down", SrpsAbilityNodes.DIRECTION, 0, 0, 4);
        var shooter = circuit(h, SrpsTriggers.HIT, down, arrowNode);
        Vec3 center = shooter.getEyePosition().add(shooter.getLookAngle().scale(.8));
        var floor = BlockPos.containing(center).below();
        h.getLevel().setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        PathAbilityExecution.trigger(shooter, SrpsTriggers.HIT, null, 1);
        var shot = volley(shooter, center).getFirst();
        var range = new Node("nearby", SrpsAbilityNodes.RANGE, 0, 0).withRange(new PathAbilityDesign.RangeSettings(3,false,true));
        var up = new Node("up", SrpsAbilityNodes.DIRECTION, 0, 0, 3);
        var motion = new Node("motion", SrpsAbilityNodes.MOTION, 0, 0);
        for (int tick = 0; tick < 5 && shot.getDeltaMovement().lengthSqr() > 0; tick++) shot.tick();
        for (int use = 1; use <= 4; use++) {
            for (int tick = 0; tick < 119; tick++) shot.tick();
            h.assertTrue(shot.isAlive() && shot.getDeltaMovement().equals(Vec3.ZERO)
                && Math.abs(shot.getY() - (floor.getY() + 1)) < .1, "arrow_waits_on_floor_" + use);
            var user = circuit(h, SrpsTriggers.HIT, range, up, motion);
            PathAbilityExecution.trigger(user, SrpsTriggers.HIT, null, 1);
            h.assertTrue((shot.getDeltaMovement().y > .4) == (use <= 3), "range_motion_relaunch_limit_" + use);
            if (use <= 3) {
                var target = h.spawn(EntityType.COW, new BlockPos(2, 10, 3));
                target.setPos(shot.position().add(0, .5, 0));
                float health = target.getHealth();
                for (int tick = 0; tick < 5 && target.getHealth() == health; tick++) shot.tick();
                h.assertTrue(target.getHealth() == health - 1 && shot.getOwner() == user, "relaunch_deals_one_damage_" + use);
                target.discard();
            }
        }
        shot.tick();
        h.assertTrue(shot.isRemoved(), "fourth_attempt_does_not_extend_life");
        h.succeed();
    }

    @GameTest(template="empty") public static void phasingArrowPiercesTargetsUntilProtectedWall(GameTestHelper h) {
        var arrows = new Node("arrows", SrpsAbilityNodes.HUNT_ARROW, 0, 0);
        var phase = new Node("phase", SrpsAbilityNodes.IGNORE_COLLISION, 0, 0);
        var player = circuit(h, SrpsTriggers.HIT, arrows, phase);
        Vec3 center = player.getEyePosition().add(player.getLookAngle().scale(.8));
        var wall = BlockPos.containing(center).south();
        h.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        var barrier = wall.south(3);
        h.getLevel().setBlockAndUpdate(barrier, Blocks.BEDROCK.defaultBlockState());
        var first = h.spawn(EntityType.COW, new BlockPos(2, 8, 3));
        var second = h.spawn(EntityType.COW, new BlockPos(2, 8, 4));
        var behind = h.spawn(EntityType.COW, new BlockPos(2, 8, 6));
        first.setPos(center.add(0, -.5, 2));
        second.setPos(center.add(0, -.5, 2.7));
        behind.setPos(center.add(0, -.5, 5));
        float health = first.getHealth();
        PathAbilityExecution.trigger(player, SrpsTriggers.HIT, null, 5);
        var shot = volley(player, center).getFirst();
        shot.setNoGravity(true);
        shot.setDeltaMovement(new Vec3(0, 0, 3.2));
        shot.tick();
        h.assertTrue(first.getHealth() == health - 1 && second.getHealth() == health - 1, "pierces_two_targets_past_stone_in_one_tick");
        shot.setDeltaMovement(new Vec3(0, 0, -2));
        shot.tick();
        h.assertTrue(first.getHealth() == health - 1 && second.getHealth() == health - 1, "return_pass_does_not_hit_again");
        shot.setDeltaMovement(new Vec3(0, 0, 5));
        shot.tick();
        h.assertTrue(Math.abs(shot.getZ() - barrier.getZ()) < .1 && shot.getDeltaMovement().equals(Vec3.ZERO)
            && behind.getHealth() == health, "bedrock_blocks_arrow_and_protects_target");
        shot.redirect(player, new Vec3(0, 0, -3));
        shot.tick();
        h.assertTrue(first.getHealth() == health - 2 && second.getHealth() == health - 2, "relaunched_arrow_can_pierce_same_targets_again");
        h.succeed();
    }

    @GameTest(template="empty") public static void groundedArrowPhasesUntilExpiry(GameTestHelper h) {
        var arrows = new Node("arrows", SrpsAbilityNodes.HUNT_ARROW, 0, 0);
        var down = new Node("down", SrpsAbilityNodes.DIRECTION, 0, 0, 4);
        var player = circuit(h, SrpsTriggers.BLOCK_INTERACT, down, arrows);
        var origin = h.absolutePos(new BlockPos(2, 9, 3));
        Vec3 start = Vec3.atCenterOf(origin);
        var floor = origin.below();
        h.getLevel().setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(floor.below(), Blocks.BEDROCK.defaultBlockState());
        PathAbilityExecution.triggerAt(player, SrpsTriggers.BLOCK_INTERACT, null, 1, new PathPositionParameter(start, Optional.empty()));
        var shot = volley(player, start).getFirst();
        shot.tick();
        h.assertTrue(Math.abs(shot.getY() - origin.getY()) < .1, "ordinary_arrow_lands_on_stone");
        PhasingEntities.apply(player, List.of(shot), .5);
        for (int i = 0; i < 12; i++) shot.tick();
        h.assertTrue(Math.abs(shot.getY() - floor.getY()) < .1, "phased_arrow_falls_through_stone_and_rests_on_bedrock");
        h.runAfterDelay(12, () -> {
            shot.setPos(start);
            shot.redirect(player, new Vec3(0, -.8, 0));
            shot.tick();
            h.assertTrue(Math.abs(shot.getY() - origin.getY()) < .1, "ordinary_collisions_return_after_expiry");
            for (int i = 0; i < 99; i++) shot.tick();
            h.assertTrue(shot.isAlive(), "no_number_uses_base_lifetime");
            shot.tick();
            h.assertTrue(shot.isRemoved(), "base_lifetime_expires");
            h.succeed();
        });
    }

    @GameTest(template="empty") public static void countdownStartsOnFirstPiercingHit(GameTestHelper h) {
        var arrows = new Node("arrows", SrpsAbilityNodes.HUNT_ARROW, 0, 0);
        var phase = new Node("phase", SrpsAbilityNodes.IGNORE_COLLISION, 0, 0);
        var player = circuit(h, SrpsTriggers.HIT, arrows, phase);
        Vec3 center = player.getEyePosition().add(player.getLookAngle().scale(.8));
        PathAbilityExecution.trigger(player, SrpsTriggers.HIT, null, 1.5);
        var shot = volley(player, center).getFirst();
        shot.setNoGravity(true);
        h.getLevel().setBlockAndUpdate(BlockPos.containing(center), Blocks.STONE.defaultBlockState());
        shot.setDeltaMovement(new Vec3(0, 0, .1));
        shot.tick();
        shot.setDeltaMovement(Vec3.ZERO);
        for (int tick = 0; tick < 150; tick++) shot.tick();
        h.assertTrue(shot.isAlive(), "phasing_through_stone_does_not_start_timer");
        var cow = h.spawn(EntityType.COW, new BlockPos(2, 8, 4));
        cow.setPos(center.add(0, -.5, .7));
        float health = cow.getHealth();
        shot.setDeltaMovement(new Vec3(0, 0, 1));
        shot.tick();
        h.assertTrue(cow.getHealth() == health - 1 && shot.getDeltaMovement().z > 0, "first_piercing_hit");
        shot.setDeltaMovement(Vec3.ZERO);
        for (int tick = 0; tick < 129; tick++) shot.tick();
        h.assertTrue(shot.isAlive(), "five_seconds_plus_fractional_numeric_duration");
        shot.tick();
        h.assertTrue(shot.isRemoved(), "piercing_hit_starts_timer_even_while_flying");
        h.succeed();
    }

    @GameTest(template="empty") public static void arrowheadGrantsOneRelaunchPerEquippedTier(GameTestHelper h) {
        var node = new Node("arrows", SrpsAbilityNodes.HUNT_ARROW, 0, 0);
        var player = circuit(h, SrpsTriggers.HIT, node);
        var charm = PathAccessory.RETURNING_ARROWHEAD.get();
        var path = SrpsPaths.HUNT;
        PathData.setPathExp(player, path, 75);
        h.assertTrue(!charm.canPurchaseTo(player, 1), "must_obtain_item");
        player.getInventory().setItem(0, charm.getDefaultInstance());
        player.getInventory().tick();
        h.assertTrue(charm.progress(player).tier() == 1 && player.getInventory().getItem(0).isEmpty(), "acquired_first_tier");
        for (int tier = 2; tier <= 5; tier++) {
            h.assertTrue(charm.upgradeCost(tier - 1, tier) == 5 * (1 << (tier - 2)), "doubling_upgrade_price");
        }
        PathData.setPathExp(player, path, 74);
        charm.purchaseTo(player, 5);
        h.assertTrue(charm.progress(player).tier() == 1, "reject_unaffordable_bulk_upgrade");
        PathData.setPathExp(player, path, 75);
        charm.purchaseTo(player, 5);
        h.assertTrue(charm.progress(player).tier() == 5 && PathData.getPathExp(player, path) == 0, "exact_bulk_price");
        charm.equip(player, 0);
        Vec3 center = player.getEyePosition().add(player.getLookAngle().scale(.8));
        var floor = BlockPos.containing(center).below();
        h.getLevel().setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        charm.setStrength(player, 5);
        PathAbilityExecution.trigger(player, SrpsTriggers.HIT, null, 1);
        var shots = volley(player, center);
        h.assertTrue(shots.size() == 1, "accessory_preserves_volley_size");
        var arrow = shots.getFirst();
        arrow.redirect(player, new Vec3(0, -.2, 0));
        for (int i = 0; i < 20; i++) arrow.tick();
        charm.setStrength(player, 1);
        for (int use = 1; use <= 8; use++) {
            if (use >= 5) {
                h.assertTrue(!arrow.canRedirect(player), "previous_tier_exhausted_" + use);
                charm.setStrength(player, use - 3);
            }
            if (use == 4) {
                PathAccessory.choose(player, 0, path, PathAccessory.EMPTY);
                h.assertTrue(!arrow.canRedirect(player), "unequipped_bonus_inactive");
                charm.equip(player, 0);
            }
            h.assertTrue(arrow.canRedirect(player), "permits_relaunch_" + use);
            arrow.redirect(player, new Vec3(0, -.2, 0));
            arrow.tick();
            h.assertTrue(arrow.isAlive() && arrow.getDeltaMovement().equals(Vec3.ZERO), "landed_after_relaunch");
        }
        h.assertTrue(!arrow.canRedirect(player), "ninth_relaunch_rejected");
        h.succeed();
    }
}
