package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import net.luoshu.srps.neoforge.network.BoxPreviewSync;
import java.util.UUID;
import java.util.ArrayList;
import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.i18n.Texts;
import java.util.Collections;
import java.util.Comparator;
import java.util.function.Consumer;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import java.util.List;
import java.util.Optional;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.system.path.content.BlockRangeNode;
import net.luoshu.srps.neoforge.system.path.content.AmberGrowthNode;
import net.luoshu.srps.neoforge.system.path.content.TeleportEntities;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystalGrowth;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;
import net.luoshu.srps.neoforge.system.path.general.ability.PathShapeParameter;
import net.luoshu.srps.neoforge.system.path.general.ability.PathPositionParameter;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.stream.Collectors;
import net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile;
import net.luoshu.srps.neoforge.registry.SrpsEntities;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuits;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySources;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityExecution;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule;
import net.luoshu.srps.neoforge.system.path.general.ability.PathNodeUnlocks;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyRelease;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import net.luoshu.srps.neoforge.system.skill.EnergyFlightPath;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("srps_skill")
@PrefixGameTestTemplate(false)
public final class ImaginaryEnergyGameTests {
    @GameTest(template="empty")
    public static void heldReleaseStopsAndRequiresRearm(GameTestHelper h) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "EnergyCheck")) {
            @Override public boolean hasDisconnected() { return false; }
        };
        var position = h.absolutePos(new BlockPos(1, 2, 1));
        player.setPos(position.getX(), position.getY(), position.getZ());
        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, new EnergyReleaseSettings(2, 1, 1, 1, 1));
        PathData.setMaxImaginaryEnergy(player, 40);
        PathData.setImaginaryEnergy(player, 9);
        player.tickCount = 1;
        ImaginaryEnergyRelease.setHeld(player, true);
        player.getRandom().setSeed(123L);
        h.assertTrue(player.getRandom().nextDouble() >= 0.2, "seed_rolls_a_miss");
        player.getRandom().setSeed(123L);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 8, "missed_roll_pays_upkeep_without_speed_fee");
        var bounds = new AABB(position).inflate(5);
        h.assertTrue(h.getLevel().getEntitiesOfClass(ImaginaryEnergyProjectile.class, bounds,
            shot -> shot.getOwner() == player).isEmpty(), "missed_roll_spawns_nothing");

        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, new EnergyReleaseSettings(2, 1, 5, 1, 1));
        player.tickCount = 2;
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 4, "first_batch_spends_energy_and_speed_fee");
        var shots = h.getLevel().getEntitiesOfClass(ImaginaryEnergyProjectile.class, bounds,
            shot -> shot.getOwner() == player);
        h.assertTrue(shots.size() == 1 && shots.getFirst().beamRadius() == 1, "one_beam_with_configured_radius");
        h.assertTrue(shots.getFirst().cubeWidth() > 0, "one_visible_cube_per_release");
        h.assertTrue(shots.getFirst().remainingEnergy() == 2, "saved_initial_energy");
        h.assertTrue(Math.abs(shots.getFirst().getDeltaMovement().length() - 1) < 1e-6, "saved_initial_speed");
        ImaginaryEnergyRelease.setHeld(player, false);
        player.tickCount = 3;
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 4, "release_stops_firing");
        ImaginaryEnergyRelease.setHeld(player, true);
        player.tickCount = 4;
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 0, "second_shot_exhausts_energy");
        long bursts = h.getLevel().getEntitiesOfClass(ImaginaryEnergyProjectile.class, bounds,
            shot -> shot.getOwner() == player && shot.cubeWidth() > 0).stream()
            .map(ImaginaryEnergyProjectile::beamBurst).distinct().count();
        h.assertTrue(bursts == 2, "rearming_starts_a_separate_beam");
        PathData.setImaginaryEnergy(player, 8);
        player.tickCount = 11;
        ImaginaryEnergyRelease.setHeld(player, true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 8, "heartbeat_does_not_restart_exhausted_release");
        ImaginaryEnergyRelease.setHeld(player, false);
        ImaginaryEnergyRelease.setHeld(player, true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 4, "new_press_restarts_release");
        player.tickCount = 42;
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 4, "missing_heartbeat_stops_firing");
        ImaginaryEnergyRelease.setHeld(player, false);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void releaseSettingsAcceptExpandedBounds(GameTestHelper h) {
        for (double radius : new double[]{0, 0.5, 1.5, 3, 5}) {
            var settings = new EnergyReleaseSettings(40, 1, 5, radius, 1);
            h.assertTrue(EnergyReleaseSettings.decode(settings.encode()).result().orElseThrow().equals(settings), "new_bounds_round_trip");
        }
        var saved = new EnergyReleaseSettings(5, 2, 4, 1, 1.5).encode();
        saved.putDouble("frequency", 20);
        h.assertTrue(EnergyReleaseSettings.decode(saved).result().isEmpty(), "old_probability_above_current_bound");
        var migrated = EnergyReleaseSettings.STORAGE_CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).result().orElseThrow();
        h.assertTrue(migrated.equals(new EnergyReleaseSettings(5, 2, 5, 1, 1.5)), "legacy_probability_clamps_to_new_maximum");
        saved.putDouble("frequency", 2.5);
        h.assertTrue(EnergyReleaseSettings.decode(saved).result().isEmpty(), "fractional_probability_rejected");
        saved.putDouble("frequency", 4);
        saved.putDouble("radius", 5.01);
        h.assertTrue(EnergyReleaseSettings.decode(saved).result().isEmpty(), "radius_above_bound_rejected");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void pathTurnsRaiseReleaseCost(GameTestHelper h) {
        var forward = new Vec3(0, 0, 2);
        var ahead = new Vec3(0, 0, 5);
        var side = new Vec3(3, 0, 5);
        var path = new EnergyFlightPath(List.of(forward, ahead, side));
        h.assertTrue(EnergyFlightPath.STRAIGHT.extraCostPercent() == 0
            && new EnergyFlightPath(List.of(forward, ahead)).extraCostPercent() == 0, "collinear_samples_are_free");
        h.assertTrue(path.extraCostPercent() == 5
            && new EnergyFlightPath(List.of(forward, ahead, side, ahead)).extraCostPercent() == 10
            && new EnergyFlightPath(List.of(new Vec3(0, 2, 0))).extraCostPercent() == 5, "turns_reversals_and_initial_heading");
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "EnergyTurnCost")) {
            @Override public boolean hasDisconnected() { return false; }
        };
        player.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(1, 6, 1))));
        player.tickCount = 1;
        var settings = new EnergyReleaseSettings(8, 1, 5, 0, 1, path);
        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, EnergyReleaseSettings.decode(settings.encode()).result().orElseThrow());
        PathData.setMaxImaginaryEnergy(player, 40);
        PathData.setImaginaryEnergy(player, 9.44);
        ImaginaryEnergyRelease.setHeld(player, true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        var bounds = player.getBoundingBox().inflate(3);
        h.assertTrue(h.getLevel().getEntitiesOfClass(ImaginaryEnergyProjectile.class, bounds, shot -> shot.getOwner() == player).isEmpty()
            && Math.abs(PathData.getImaginaryEnergy(player) - 1.04) < 1e-8, "unaffordable_shot_only_charges_scaled_upkeep");
        ImaginaryEnergyRelease.setHeld(player, false);
        PathData.setImaginaryEnergy(player, 9.45);
        ImaginaryEnergyRelease.setHeld(player, true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        ImaginaryEnergyRelease.setHeld(player, false);
        h.assertTrue(h.getLevel().getEntitiesOfClass(ImaginaryEnergyProjectile.class, bounds, shot -> shot.getOwner() == player).size() == 1
            && PathData.getImaginaryEnergy(player) == 0, "exact_fractional_cost_fires_once");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void drawnReleaseTurnsWithinTick(GameTestHelper h) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "EnergyPath")) {
            @Override public boolean hasDisconnected() { return false; }
        };
        var points = List.of(new Vec3(0, 0, 1), new Vec3(2, 0, 1), new Vec3(2, 1, 1));
        var settings = new EnergyReleaseSettings(8, 1, 5, 0, 3, new EnergyFlightPath(points));
        var saved = settings.encode();
        h.assertTrue(EnergyReleaseSettings.decode(saved).result().orElseThrow().equals(settings), "flight_path_round_trip");
        var legacy = new net.minecraft.nbt.ListTag();
        for (var point : points) legacy.add(new net.minecraft.nbt.IntArrayTag(new int[]{(int) point.x, (int) point.y, (int) point.z}));
        saved.put("flight_path", legacy);
        h.assertTrue(EnergyReleaseSettings.decode(saved).result().orElseThrow().equals(settings), "legacy_grid_path_round_trip");
        saved.putIntArray("flight_path", new int[]{0, 9 * 256, 256});
        h.assertTrue(EnergyReleaseSettings.decode(saved).result().isEmpty(), "out_of_layer_path_rejected");
        saved.remove("flight_path");
        h.assertTrue(EnergyReleaseSettings.decode(saved).result().orElseThrow().path().points().isEmpty(), "legacy_straight_path");
        player.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(3, 10, 1))));
        player.setYRot(0);
        player.setXRot(0);
        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, settings);
        PathData.setMaxImaginaryEnergy(player, 40);
        PathData.setImaginaryEnergy(player, 40);
        ImaginaryEnergyRelease.setHeld(player, true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        ImaginaryEnergyRelease.setHeld(player, false);
        var shot = h.getLevel().getEntitiesOfClass(ImaginaryEnergyProjectile.class, player.getBoundingBox().inflate(4),
            entity -> entity.getOwner() == player).getFirst();
        var origin = shot.position();
        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, EnergyReleaseSettings.DEFAULT);
        player.setYRot(90);
        shot.tick();
        h.assertTrue(shot.position().distanceToSqr(origin.add(-2, 0, 1)) < 1e-6, "shot_keeps_launch_frame_and_full_tick_distance");
        h.assertTrue(Math.abs(shot.remainingEnergy() - 7.9) < 1e-6, "corners_consume_one_tick");
        h.assertTrue(shot.beamTurns().size() >= 2 && shot.beamTurns().getFirst().equals(origin)
            && shot.beamTurns().get(1).distanceToSqr(origin.add(0, 0, 1)) < 1e-6, "beam_keeps_launch_and_first_turn");
        var tracked = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), h.getLevel());
        tracked.setPos(shot.position());
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), player.registryAccess());
        try {
            shot.writeSpawnData(buffer);
            tracked.readSpawnData(buffer);
        } finally {
            buffer.release();
        }
        h.assertTrue(tracked.beamTurns().equals(shot.beamTurns()) && tracked.muzzleOffset().equals(shot.muzzleOffset())
            && tracked.viewOffset().equals(shot.viewOffset())
            && origin.add(tracked.viewOffset()).distanceToSqr(player.getEyePosition().add(0, 0, 0.45)) < 1e-6,
            "tracking_mid_flight_keeps_beam");
        tracked.tick();
        h.assertTrue(tracked.position().distanceToSqr(origin.add(-2, 2.97, 1)) < 1e-6, "tracking_mid_flight_resumes_remaining_path");
        h.getLevel().setBlockAndUpdate(BlockPos.containing(origin.add(-2, 2, 1)), Blocks.STONE.defaultBlockState());
        shot.tick();
        h.assertTrue(shot.isRemoved(), "continued_final_leg_hits_block");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void launchFramesRespectAimAndPosition(GameTestHelper h) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "EnergyFrame")) {
            @Override public boolean hasDisconnected() { return false; }
        };
        PathData.setMaxImaginaryEnergy(player, 1000);
        PathData.setImaginaryEnergy(player, 1000);
        var start = Vec3.atCenterOf(h.absolutePos(new BlockPos(1, 9, 1)));
        var bend = new EnergyFlightPath(List.of(new Vec3(1, 1, 2), new Vec3(0, 1, 3)));
        for (var frame : EnergyReleaseSettings.Frame.values()) {
            for (var path : List.of(EnergyFlightPath.STRAIGHT, bend)) {
                var settings = new EnergyReleaseSettings(2, 1, 5, 1, 1, path, frame);
                var tag = settings.encode();
                h.assertTrue(EnergyReleaseSettings.decode(tag).getOrThrow().equals(settings), "launch_frame_round_trip");
                tag.remove("launch_frame");
                h.assertTrue(EnergyReleaseSettings.decode(tag).getOrThrow().frame() == EnergyReleaseSettings.Frame.VIEW, "legacy_frame_follows_view");
                tag.putString("launch_frame", "unknown");
                h.assertTrue(EnergyReleaseSettings.decode(tag).result().isEmpty(), "unknown_frame_rejected");
                player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, settings);
                for (int pose = 0; pose < 2; pose++) {
                    player.setPos(start.add(3 * pose, pose, 0));
                    player.setYRot(90 * pose);
                    player.setXRot(-45 * pose);
                    player.tickCount++;
                    ImaginaryEnergyRelease.setHeld(player, true);
                    NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
                    ImaginaryEnergyRelease.setHeld(player, false);
                    var origin = player.getEyePosition().add(0, -0.1, 0);
                    var forward = frame == EnergyReleaseSettings.Frame.RELATIVE ? new Vec3(0, 0, 1) : player.getLookAngle().normalize();
                    var right = forward.cross(new Vec3(0, 1, 0)).normalize();
                    var direction = path == bend ? right.add(right.cross(forward)).add(forward.scale(2)).normalize() : forward;
                    var shots = h.getLevel().getEntitiesOfClass(ImaginaryEnergyProjectile.class, player.getBoundingBox().inflate(3),
                        shot -> shot.getOwner() == player);
                    h.assertTrue(shots.size() == 1 && shots.getFirst().position().distanceToSqr(origin) < 1e-9,
                        "launch_origin_follows_player");
                    var shot = shots.getFirst();
                    h.assertTrue(shot.getDeltaMovement().distanceToSqr(direction) < 1e-8, "flight_uses_launch_frame");
                    var expected = ImaginaryEnergyRelease.predictFlight(player).orElseThrow().impact();
                    for (int i = 0; i < 12 && !shot.isRemoved(); i++) shot.tick();
                    h.assertTrue(shot.isRemoved() && shot.position().distanceToSqr(expected.getLocation()) < 1e-8,
                        "predicted_air_endpoint_matches_central_shot_in_both_frames");
                }
            }
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void longFlightPathSync(GameTestHelper h) {
        var points = java.util.stream.IntStream.range(1, 8193)
            .mapToObj(i -> new Vec3(i / 256.0, 0, (i % 7) / 256.0)).toList();
        var settings = new EnergyReleaseSettings(8, 1, 5, 0, 1, new EnergyFlightPath(points));
        h.assertTrue(EnergyReleaseSettings.decode(settings.encode()).getOrThrow().equals(settings), "long_subgrid_path_storage");
        var shot = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), h.getLevel());
        var tracked = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), h.getLevel());
        shot.follow(points);
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            shot.writeSpawnData(buffer);
            tracked.readSpawnData(buffer);
            buffer.clear();
            tracked.writeSpawnData(buffer);
            h.assertTrue(buffer.readVarInt() == points.size(), "full_spawn_path_count");
            for (var point : points) h.assertTrue(buffer.readVec3().equals(point), "full_spawn_path_shape");
        } finally {
            buffer.release();
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void pointReleaseUsesDiscountedHighEnergy(GameTestHelper h) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "EnergyPoint")) {
            @Override public boolean hasDisconnected() { return false; }
        };
        var position = h.absolutePos(new BlockPos(1, 2, 1));
        player.setPos(Vec3.atBottomCenterOf(position));
        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, new EnergyReleaseSettings(40, 1, 5, 0, 1));
        PathData.setMaxImaginaryEnergy(player, 40);
        PathData.setImaginaryEnergy(player, 40);
        player.tickCount = 1;
        ImaginaryEnergyRelease.setHeld(player, true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        var shots = h.getLevel().getEntitiesOfClass(ImaginaryEnergyProjectile.class, new AABB(position).inflate(5),
            shot -> shot.getOwner() == player);
        h.assertTrue(shots.size() == 1 && shots.getFirst().remainingEnergy() == 40, "point_launch_keeps_full_projectile_energy");
        h.assertTrue(shots.getFirst().cubeWidth() > 0, "zero_radius_cube_visible");
        var full = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), h.getLevel());
        var curved = new EnergyReleaseSettings(40, 10, 5, 5, 3, EnergyFlightPath.STRAIGHT, EnergyReleaseSettings.Frame.VIEW, true, 0x702AD4BE);
        h.assertTrue(EnergyReleaseSettings.decode(curved.encode()).getOrThrow().curvedBeam(), "curved_beam_saved");
        h.assertTrue(EnergyReleaseSettings.decode(curved.encode()).getOrThrow().beamArgb() == 0x702AD4BE, "beam_color_and_alpha_saved");
        var legacy = curved.encode();
        legacy.remove("beam_argb");
        h.assertTrue(EnergyReleaseSettings.decode(legacy).getOrThrow().beamArgb() == 0xFFFFFFFF, "legacy_beam_is_white");
        legacy.remove("curved_beam");
        h.assertTrue(!EnergyReleaseSettings.decode(legacy).getOrThrow().curvedBeam(), "legacy_beam_is_straight");
        full.showReleaseCube(curved, 7);
        var tracked = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), h.getLevel());
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), player.registryAccess());
        try {
            full.writeSpawnData(buffer);
            tracked.readSpawnData(buffer);
        } finally {
            buffer.release();
        }
        h.assertTrue(full.cubeWidth() == 5 && tracked.beamRadius() == 5 && tracked.beamBurst() == 7 && tracked.curvedBeam(),
            "full_width_beam_preserves_radius_and_burst_on_tracking");
        h.assertTrue(tracked.beamArgb() == curved.beamArgb(), "tracking_keeps_launch_color_and_alpha");
        h.assertTrue(PathData.getImaginaryEnergy(player) == 9, "high_energy_upkeep_is_thirty_plus_speed_fee");
        ImaginaryEnergyRelease.setHeld(player, false);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void thresholdDependsOnFlightTime(GameTestHelper h) {
        var start = h.absolutePos(new BlockPos(1, 4, 1));
        for (int offset = 0; offset <= 8; offset++)
            h.getLevel().setBlockAndUpdate(start.above(offset), Blocks.AIR.defaultBlockState());
        for (double speed : new double[]{0.5, 2.5}) {
            var projectile = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), h.getLevel());
            projectile.setPos(start.getX() + .5, start.getY() + .5, start.getZ() + .5);
            projectile.setEnergy(2, 1.7);
            projectile.setDeltaMovement(new Vec3(0, speed, 0));
            h.getLevel().addFreshEntity(projectile);
            projectile.tick();
            projectile.tick();
            h.assertTrue(!projectile.isRemoved() && projectile.remainingEnergy() > 1.7, "flies_above_threshold");
            projectile.tick();
            h.assertTrue(projectile.isRemoved() && projectile.remainingEnergy() == 1.7, "threshold_ends_flight_at_either_speed");
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void wideBeamHitsFirstContactAcrossItsWidth(GameTestHelper h) {
        var player = TeleportGameTests.player(h, "EnergyWidth");
        var level = h.getLevel();
        var start = h.absolutePos(new BlockPos(1, 52, 1));
        player.setPos(start.getCenter());
        player.setYRot(0);
        player.setXRot(0);
        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, new EnergyReleaseSettings(8, 1, 5, 5, 3));
        PathData.setMaxImaginaryEnergy(player, 100);
        PathData.setImaginaryEnergy(player, 100);
        ImaginaryEnergyRelease.setHeld(player, true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        ImaginaryEnergyRelease.setHeld(player, false);
        var shots = level.getEntitiesOfClass(ImaginaryEnergyProjectile.class, new AABB(start).inflate(7),
            shot -> shot.getOwner() == player);
        h.assertTrue(shots.size() == 1, "max_radius_spawns_one_entity");
        var shot = shots.getFirst();
        h.assertTrue(shot.cubeWidth() == 5, "full_beam_width");
        var center = shot.blockPosition();
        var edge = EntityType.COW.create(level);
        edge.setPos(shot.position().add(3, -0.6, 2));
        level.addFreshEntity(edge);
        var block = center.south(1);
        level.setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
        var hits = new ArrayList<net.minecraft.world.phys.HitResult>();
        Consumer<net.neoforged.neoforge.event.entity.ProjectileImpactEvent> listen = event -> {
            if (event.getProjectile().getOwner() == player) hits.add(event.getRayTraceResult());
        };
        NeoForge.EVENT_BUS.addListener(listen);
        try {
            shot.tick();
            shot.tick();
            h.assertTrue(shot.isRemoved() && hits.size() == 1 && hits.getFirst() instanceof net.minecraft.world.phys.BlockHitResult wall
                && wall.getBlockPos().equals(block), "near_block_consumes_entire_beam_once");
            level.removeBlock(block, false);
            level.setBlockAndUpdate(center.south(3), Blocks.STONE.defaultBlockState());
            var forecast = ImaginaryEnergyRelease.predictFlight(player).orElseThrow().impact();
            h.assertTrue(forecast instanceof net.minecraft.world.phys.EntityHitResult predicted && predicted.getEntity() == edge,
                "forecast_sees_nearer_off_axis_target");
            ImaginaryEnergyRelease.setHeld(player, true);
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
            ImaginaryEnergyRelease.setHeld(player, false);
            var next = level.getEntitiesOfClass(ImaginaryEnergyProjectile.class, new AABB(start).inflate(7),
                entity -> !entity.isRemoved() && entity.getOwner() == player).getFirst();
            next.tick();
            next.tick();
            h.assertTrue(next.isRemoved() && hits.size() == 2 && hits.getLast() instanceof net.minecraft.world.phys.EntityHitResult actual
                && actual.getEntity() == edge && actual.getLocation().distanceToSqr(forecast.getLocation()) < 1e-8,
                "edge_hit_consumes_entire_beam_once");
        } finally {
            NeoForge.EVENT_BUS.unregister(listen);
            edge.discard();
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void projectileSweepsIntoBlock(GameTestHelper h) {
        var start = h.absolutePos(new BlockPos(1, 2, 1));
        var target = start.offset(2, 0, 0);
        h.getLevel().setBlockAndUpdate(target, Blocks.STONE.defaultBlockState());
        var projectile = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), h.getLevel());
        projectile.setPos(start.getX() + .5, start.getY() + .5, start.getZ() + .5);
        projectile.setDeltaMovement(new Vec3(3, 0, 0));
        h.getLevel().addFreshEntity(projectile);
        projectile.tick();
        h.assertTrue(projectile.isRemoved(), "block_hit_removes_projectile_without_tunneling");
        h.assertTrue(h.getLevel().getBlockState(target).is(Blocks.STONE), "placeholder_does_not_modify_block");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void projectileSweepsIntoEntity(GameTestHelper h) {
        var start = h.absolutePos(new BlockPos(1, 2, 1));
        var target = EntityType.PIG.create(h.getLevel());
        target.setNoAi(true);
        target.setPos(start.getX() + 2, start.getY(), start.getZ() + .5);
        h.getLevel().addFreshEntity(target);
        float health = target.getHealth();
        var projectile = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), h.getLevel());
        projectile.setPos(start.getX() + .5, start.getY() + .4, start.getZ() + .5);
        projectile.setDeltaMovement(new Vec3(3, 0, 0));
        h.getLevel().addFreshEntity(projectile);
        projectile.tick();
        h.assertTrue(projectile.isRemoved(), "entity_hit_removes_projectile_without_tunneling");
        h.assertTrue(target.getHealth() == health, "placeholder_does_not_damage_entity");
        target.discard();
        h.succeed();
    }

    @GameTest(template="empty")
    public static void projectilePositionTriggersEachImpactInTheSameTick(GameTestHelper h) {
        var player = TeleportGameTests.player(h, "EnergyPosition");
        var start = h.absolutePos(new BlockPos(1, 2, 1));
        player.setPos(Vec3.atBottomCenterOf(start));
        var teleport = new PathAbilityDesign.Node("teleport", SrpsAbilityNodes.TELEPORT, 0, 0);
        configureImpact(player, SrpsPaths.TRAILBLAZE, List.of(teleport),
            List.of(new PathAbilityDesign.Edge("root.0", "teleport")));
        var state = player.getData(SrpsPathData.CIRCUIT_STATE);
        long now = PathRewards.time(player);
        state.defer(SrpsPaths.TRAILBLAZE, 0, now, () -> {});
        state.resume(now);
        h.assertTrue(!state.sourceReady(SrpsPaths.TRAILBLAZE, 0, now), "existing_source_lock_is_active");

        var expiryPosition = Vec3.atBottomCenterOf(start.above(2));
        var expired = spawnEnergy(player, expiryPosition, Vec3.ZERO, 0.1, 0);
        expired.tick();
        h.assertTrue(expired.isRemoved() && player.position().distanceToSqr(expiryPosition) < 1e-6,
            "zero_energy_expiry_triggers_with_position_and_no_entity");

        var stone = start.offset(2, 0, 0);
        h.getLevel().setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        var impactPosition = Vec3.atBottomCenterOf(stone.above());
        var impact = spawnEnergy(player, impactPosition.add(0, 1, 0), new Vec3(0, -2, 0), 4, 1);
        impact.tick();
        h.assertTrue(impact.isRemoved() && player.position().distanceToSqr(impactPosition) < 1e-6,
            "second_projectile_triggers_same_tick_at_exact_block_contact");

        player.setPos(expiryPosition);
        impact.tick();
        h.assertTrue(player.position().distanceToSqr(expiryPosition) < 1e-6, "projectile_cannot_dispatch_twice");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void teleportResolvesEachOptionalInputIndependently(GameTestHelper h) {
        var player=TeleportGameTests.player(h,"EnergyPriority");
        var start=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,16,1)));
        player.setPos(start);
        var pig=h.spawn(EntityType.PIG,new BlockPos(3,4,1));
        pig.setNoAi(true);
        var end=new PathPositionParameter(start.add(0,2,2),Optional.empty());
        h.assertTrue(PathAbilityExecution.canHarm(player,pig),"movable_hit_entity");
        h.assertTrue(h.getLevel().noCollision(pig,pig.getBoundingBox().move(end.pos().subtract(pig.position()))),"open_destination_for_hit_entity");
        var teleport=new PathAbilityDesign.Node("teleport",SrpsAbilityNodes.TELEPORT,0,0);
        var self=new PathAbilityDesign.Node("self",SrpsAbilityNodes.SELF,0,0);
        configureImpact(player,SrpsPaths.TRAILBLAZE,List.of(teleport),List.of(new PathAbilityDesign.Edge("root.0","teleport")));
        PathAbilityExecution.triggerAt(player,SrpsTriggers.IMAGINARY_ENERGY_HIT,pig,3,end);
        h.assertTrue(pig.position().distanceToSqr(end.pos())<1e-6 && player.position().equals(start),"hit_entity_precedes_default_self: pig="+pig.position()+" end="+end.pos()+" player="+player.position()+" start="+start+" status="+player.getData(SrpsPathData.CIRCUIT_STATE).status());
        var pigPos=pig.position();
        var emptyTargets=PathAbilityExecution.Frame.empty().withTargets(List.of());
        h.assertTrue(TeleportEntities.apply(player,emptyTargets,end)==null && player.position().equals(start),"explicit_empty_selection_never_teleports_self");
        var next=new PathPositionParameter(start.add(0,2,0),Optional.empty());
        PathAbilityExecution.triggerAt(player,SrpsTriggers.IMAGINARY_ENERGY_HIT,null,0,next);
        h.assertTrue(player.position().distanceToSqr(next.pos())<1e-6,"missing_hit_entity_uses_self");
        configureImpact(player,SrpsPaths.TRAILBLAZE,List.of(self,teleport),List.of(new PathAbilityDesign.Edge("root.0","self"),new PathAbilityDesign.Edge("self","teleport")));
        var override=new PathPositionParameter(start,Optional.empty());
        PathAbilityExecution.triggerAt(player,SrpsTriggers.IMAGINARY_ENERGY_HIT,pig,2,override);
        h.assertTrue(player.position().distanceToSqr(start)<1e-6 && pig.position().equals(pigPos),"explicit_self_precedes_hit_entity");
        pig.discard();
        h.succeed();
    }

    @GameTest(template="empty")
    public static void projectileHealingKeepsEnergyAndBypassesResultCooldown(GameTestHelper h) {
        var player = TeleportGameTests.player(h, "EnergyTarget");
        var start = h.absolutePos(new BlockPos(1, 2, 1));
        player.setPos(Vec3.atBottomCenterOf(start));
        var path = SrpsPaths.ABUNDANCE;
        var nodes = List.of(
            new PathAbilityDesign.Node("constant", SrpsAbilityNodes.CONSTANT, 0, 0),
            new PathAbilityDesign.Node("value", SrpsAbilityNodes.EVENT_VALUE, 0, 0),
            new PathAbilityDesign.Node("other", SrpsAbilityNodes.OTHER, 0, 0),
            new PathAbilityDesign.Node("heal", SrpsAbilityNodes.HEAL, 0, 0));
        var edges = List.of(new PathAbilityDesign.Edge("root.0", "constant"),
            new PathAbilityDesign.Edge("constant", "value"), new PathAbilityDesign.Edge("value", "other"),
            new PathAbilityDesign.Edge("other", "heal"));
        configureImpact(player, path, nodes, edges);
        var state = player.getData(SrpsPathData.CIRCUIT_STATE);
        long now = PathRewards.time(player);
        state.activate(path);
        state.cooldown("heal", now, 5);
        var pig = h.spawn(EntityType.PIG, new BlockPos(3, 2, 1));
        pig.setNoAi(true);
        pig.setHealth(2);
        player.setHealth(5);
        var expired = spawnEnergy(player, Vec3.atBottomCenterOf(start.above(2)), Vec3.ZERO, 1.05, 1);
        expired.tick();
        h.assertTrue(expired.isRemoved() && player.getHealth() == 5 && pig.getHealth() == 2,
            "entity_required_branch_skips_expiration_without_target");
        var launch = Vec3.atBottomCenterOf(start).add(0, 0.4, 0);
        var first = spawnEnergy(player, launch, new Vec3(0.25, 0, 0), 2, 1);
        first.tick();
        h.assertTrue(!first.isRemoved(), "flight_spends_energy_before_impact");
        first.setDeltaMovement(new Vec3(3, 0, 0));
        first.tick();
        double amount = nodes.getLast().actionValue(1.9);
        h.assertTrue(first.isRemoved() && Math.abs(pig.getHealth() - (2 + amount)) < 1e-4,
            "entity_hit_uses_remaining_energy_even_after_constant_node");
        float health = pig.getHealth();
        var second = spawnEnergy(player, launch, new Vec3(3, 0, 0), 2, 1);
        second.tick();
        h.assertTrue(second.isRemoved() && Math.abs(pig.getHealth() - (health + nodes.getLast().actionValue(2.0))) < 1e-4,
            "same_tick_projectiles_heal_even_with_existing_cooldown");
        h.assertTrue(!state.ready("heal", now) && state.ready("heal", now + 5), "projectile_does_not_change_existing_cooldown");

        PathAbilityCircuits.applyPreset(player, path, new PathAbilityDesign.Graph(nodes, edges),
            Collections.nCopies(5, new PathAbilityRule(SrpsTriggers.HIT, List.of())));
        health = pig.getHealth();
        PathAbilityExecution.trigger(player, SrpsTriggers.HIT, pig, 2);
        h.assertTrue(pig.getHealth() == health, "ordinary_trigger_still_checks_result_cooldown");
        pig.discard();
        h.succeed();
    }

    @GameTest(template="empty")
    public static void healPrefersExplicitNumberThenRemainingEnergy(GameTestHelper h) {
        var player=TeleportGameTests.player(h,"EnergyAmount");
        var pig=h.spawn(EntityType.PIG,new BlockPos(3,4,1));
        pig.setNoAi(true);
        pig.setHealth(2);
        var end=new PathPositionParameter(pig.position(),Optional.empty());
        var heal=new PathAbilityDesign.Node("heal",SrpsAbilityNodes.HEAL,0,0);
        var constant=new PathAbilityDesign.Node("two",SrpsAbilityNodes.CONSTANT,0,0).withPreset(1);
        configureImpact(player,SrpsPaths.ABUNDANCE,List.of(heal),List.of(new PathAbilityDesign.Edge("root.0","heal")));
        PathAbilityExecution.triggerAt(player,SrpsTriggers.IMAGINARY_ENERGY_HIT,pig,0,end);
        h.assertTrue(pig.getHealth()==2,"offered_zero_precedes_default_heal");
        PathAbilityExecution.triggerAt(player,SrpsTriggers.IMAGINARY_ENERGY_HIT,pig,3,end);
        h.assertTrue(pig.getHealth()==5,"offered_energy_precedes_default_heal");
        configureImpact(player,SrpsPaths.ABUNDANCE,List.of(constant,heal),List.of(new PathAbilityDesign.Edge("root.0","two"),new PathAbilityDesign.Edge("two","heal")));
        PathAbilityExecution.triggerAt(player,SrpsTriggers.IMAGINARY_ENERGY_HIT,pig,4,end);
        h.assertTrue(pig.getHealth()==7,"constant_overrides_energy_without_overriding_hit_entity");
        pig.discard();
        h.succeed();
    }

    @GameTest(template="empty")
    public static void projectileCooldownBypassSurvivesWait(GameTestHelper h) {
        var player = TeleportGameTests.player(h, "EnergyWait");
        var start = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1, 2, 1)));
        player.setPos(start);
        var path = SrpsPaths.ABUNDANCE;
        var wait = new PathAbilityDesign.Node("wait", SrpsAbilityNodes.WAIT_TRIGGER, 0, 0);
        var heal = new PathAbilityDesign.Node("heal", SrpsAbilityNodes.HEAL, 0, 0);
        configureImpact(player, path, List.of(wait, heal), List.of(new PathAbilityDesign.Edge("root.0", "wait"),
            new PathAbilityDesign.Edge("wait", "heal")));
        player.setHealth(4);
        var state = player.getData(SrpsPathData.CIRCUIT_STATE);
        long now = PathRewards.time(player);
        state.activate(path);
        state.cooldown("heal", now, 100);
        spawnEnergy(player, start.add(0, 2, 0), Vec3.ZERO, 2.05, 2).tick();
        spawnEnergy(player, start.add(0, 2, 0), Vec3.ZERO, 2.05, 2).tick();
        state.resume(now + 19);
        h.assertTrue(player.getHealth() == 4, "waiting_still_delays_both_activations");
        state.resume(now + 20);
        h.assertTrue(Math.abs(player.getHealth() - (4 + 2 * heal.actionValue(2.0))) < 1e-4
            && state.sourceReady(path, 0, now + 20), "both_delayed_projectile_results_bypass_cooldown");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void crystallizeCanRunTwiceWithoutCooldown(GameTestHelper h) {
        var player = TeleportGameTests.player(h, "EnergyCrystal");
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1, 2, 1))));
        var path = SrpsPaths.PRESERVATION;
        var crystal = new PathAbilityDesign.Node("crystal", SrpsAbilityNodes.AMBER_CREATE, 0, 0);
        var nodes = List.of(crystal);
        var edges = List.of(new PathAbilityDesign.Edge("root.0", "crystal"));
        configureImpact(player, path, nodes, edges);
        PathData.setLevel(player, path, 20);
        PathAbilityCircuits.applyPreset(player, path, new PathAbilityDesign.Graph(nodes, edges),
            Collections.nCopies(5, new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT, List.of())));
        var first = h.absolutePos(new BlockPos(2, 3, 1));
        var second = first.offset(2, 0, 0);
        PathAbilityExecution.triggerBlock(player, SrpsTriggers.BLOCK_INTERACT, first);
        PathAbilityExecution.triggerBlock(player, SrpsTriggers.BLOCK_INTERACT, second);
        h.assertTrue(h.getLevel().getBlockState(first).is(SrpsBlocks.AMBER_CRYSTAL.get())
            && h.getLevel().getBlockState(second).is(SrpsBlocks.AMBER_CRYSTAL.get()),
            "two_crystals_can_be_created_in_same_tick_by_normal_trigger");
        h.assertTrue(player.getData(SrpsPathData.CIRCUIT_STATE).ready("crystal", PathRewards.time(player)),
            "crystallize_does_not_write_cooldown");
        h.succeed();
    }

    private static void hitPosition(ServerPlayer player,BlockPos pos,double value) {
        PathAbilityExecution.triggerAt(player,SrpsTriggers.IMAGINARY_ENERGY_HIT,null,value,
            new PathPositionParameter(Vec3.atCenterOf(pos),Optional.empty()));
    }

    @GameTest(template="empty")
    public static void boxSelectMovesTerrainAsOneStack(GameTestHelper h) {
        var player=TeleportGameTests.player(h,"BoxTerrain");
        var origin=h.absolutePos(new BlockPos(1,4,1));
        player.setPos(Vec3.atCenterOf(origin.above(3)));
        var level=h.getLevel();
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.BLOCK_RANGE,0,0);
        range=((BlockRangeNode)range.kind().definition()).configure(range,1.0);
        var box=new PathAbilityDesign.Node("box",SrpsAbilityNodes.BOX_SELECT,0,0);
        var graph=new PathAbilityDesign.Graph(List.of(range,box),List.of(new PathAbilityDesign.Edge("root.0","range"),new PathAbilityDesign.Edge("range","box")));
        configureImpact(player,SrpsPaths.TRAILBLAZE,graph.nodes(),graph.edges());
        h.assertTrue(!PathAbilityCircuits.canConfigureRule(player,SrpsPaths.TRAILBLAZE,0,new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT,List.of())),
            "ordinary_position_trigger_cannot_drive_an_energy_node");
        for(var pos:BlockPos.betweenClosed(origin.offset(-1,-1,-1),origin.offset(5,1,1)))level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        var barrel=Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING,Direction.WEST);
        level.setBlockAndUpdate(origin,barrel);
        ((BarrelBlockEntity)level.getBlockEntity(origin)).setItem(0,new ItemStack(Items.DIAMOND,7));
        level.setBlockAndUpdate(origin.east(),Blocks.COPPER_BLOCK.defaultBlockState());
        hitPosition(player,origin,1);
        PathAbilityExecution.triggerBlock(player,SrpsTriggers.BLOCK_INTERACT,origin.west());
        h.assertTrue(level.getBlockState(origin)==barrel,"another_source_keeps_previous_selection");
        level.setBlockAndUpdate(origin.east(2),Blocks.BEDROCK.defaultBlockState());
        Consumer<BlockEvent.EntityPlaceEvent> protectLanding=event -> {
            if(event.getEntity()==player && event.getPos().equals(origin.east().above()))event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(protectLanding);
        try {hitPosition(player,origin.east(),2);}
        finally {NeoForge.EVENT_BUS.unregister(protectLanding);}
        h.assertTrue(level.getBlockState(origin)==barrel && level.getBlockState(origin.east()).is(Blocks.COPPER_BLOCK)
            && level.isEmptyBlock(origin.east().above()),"denied_fallback_preserves_whole_selection");
        hitPosition(player,origin.east(),2);
        h.assertTrue(level.getBlockState(origin.east().above())==barrel && level.getBlockState(origin.east(2).above()).is(Blocks.COPPER_BLOCK)
            && level.getBlockState(origin.east(2)).is(Blocks.BEDROCK) && level.isEmptyBlock(origin),"blocked_destination_lifts_whole_stack");
        level.setBlockAndUpdate(origin.east(2),Blocks.AIR.defaultBlockState());
        hitPosition(player,origin.east(),3);
        h.assertTrue(level.isEmptyBlock(origin) && level.getBlockState(origin.east())==barrel && level.getBlockState(origin.east(2)).is(Blocks.COPPER_BLOCK),
            "overlapping_translation_moves_every_frame_exactly_once");
        hitPosition(player,origin.east(3),4);
        var moved=level.getBlockEntity(origin.east(3));
        h.assertTrue(moved instanceof BarrelBlockEntity container && container.getItem(0).is(Items.DIAMOND) && container.getItem(0).getCount()==7
            && level.isEmptyBlock(origin.east()) && level.isEmptyBlock(origin.east(2)) && level.getBlockState(origin.east(4)).is(Blocks.COPPER_BLOCK),
            "next_hit_moves_same_blocks_with_inventory_and_orientation");
        h.succeed();
    }

    @GameTest(template="empty",batch="box_scan")
    public static void boxScanOnlyPulsesOnNewPress(GameTestHelper h) {
        var level=h.getLevel();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BoxScan")) {
            @Override public boolean hasDisconnected() {return false;}
        };
        var source=h.absolutePos(new BlockPos(0,45,0));
        player.setPos(source.west(5).getCenter());
        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS,new EnergyReleaseSettings(8,1,5,0,1));
        var sent=AbilityMovementGameTests.connection(h,player);
        java.util.function.Supplier<List<BoxPreviewSync>> scans=() -> sent.stream()
            .filter(net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket.class::isInstance)
            .map(p -> ((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)p).payload())
            .filter(BoxPreviewSync.class::isInstance).map(BoxPreviewSync.class::cast).toList();
        Runnable tick=() -> {player.tickCount++;NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));};
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.BLOCK_RANGE,0,0);
        var box=new PathAbilityDesign.Node("box",SrpsAbilityNodes.BOX_SELECT,0,0);
        configureImpact(player,SrpsPaths.TRAILBLAZE,List.of(range,box),List.of(
            new PathAbilityDesign.Edge("root.0","range"),new PathAbilityDesign.Edge("range","box")));
        player.setPos(source.south(4).getCenter());
        player.setYRot(180);player.setXRot(16);
        level.setBlockAndUpdate(source,Blocks.COPPER_BLOCK.defaultBlockState());
        for(int i=0;i<15;i++)tick.run();
        h.assertTrue(scans.get().size()==0,"no_scan_while_idle");
        ImaginaryEnergyRelease.setHeld(player,true);tick.run();
        ImaginaryEnergyRelease.setHeld(player,true);tick.run();tick.run();
        h.assertTrue(scans.get().size()==1,"first_capture_previews_once_per_press");
        ImaginaryEnergyRelease.setHeld(player,false);
        var preview=scans.get().getFirst();
        var capture=(ImaginaryEnergyProjectile)level.getEntity(preview.projectileId());
        h.assertTrue(capture!=null && preview.flightTicks()>0 && preview.cells().contains(source),"forecast_identifies_shot_and_surface");
        capture.setDeltaMovement(capture.getDeltaMovement().scale(.16));
        for(int i=0;i<24;i++)capture.tick();
        h.assertTrue(!capture.isRemoved() && preview.flightTicks()<24 && scans.get().size()==1,"no_confirmation_after_estimate_expires");
        for(int i=0;i<55 && !capture.isRemoved();i++)capture.tick();
        h.assertTrue(capture.isRemoved() && scans.get().size()==2,"actual_capture_confirms_once");
        var confirmed=scans.get().getLast();
        h.assertTrue(confirmed.projectileId()==preview.projectileId() && confirmed.flightTicks()==0 && confirmed.cells().contains(source),
            "confirm_same_projectile_and_selected_surface");
        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS,new EnergyReleaseSettings(2,1,5,0,1));
        player.setYRot(0);player.setXRot(0);
        ImaginaryEnergyRelease.setHeld(player,true);tick.run();
        var shots=level.getEntitiesOfClass(ImaginaryEnergyProjectile.class,player.getBoundingBox().inflate(4),
            shot -> shot.getOwner()==player && shot.getDeltaMovement().z>0);
        h.assertTrue(shots.size()==1 && scans.get().size()==2,"move_shot_has_no_launch_scan");
        var move=shots.getFirst();
        for(int i=0;i<12 && !move.isRemoved();i++)move.tick();
        h.assertTrue(move.isRemoved() && level.isEmptyBlock(source) && scans.get().size()==2,"successful_move_has_no_impact_scan");
        ImaginaryEnergyRelease.setHeld(player,false);
        configureImpact(player,SrpsPaths.TRAILBLAZE,List.of(),List.of());
        ImaginaryEnergyRelease.setHeld(player,true);tick.run();
        h.assertTrue(scans.get().size()==2,"ordinary_energy_shot_has_no_grid");
        ImaginaryEnergyRelease.setHeld(player,false);
        level.getEntitiesOfClass(ImaginaryEnergyProjectile.class,player.getBoundingBox().inflate(4),
            shot -> shot.getOwner()==player).forEach(ImaginaryEnergyProjectile::discard);
        h.succeed();
    }

    @GameTest(template="empty",batch="terrain_projectiles")
    public static void boxMovesDirectBlockHitsToAirEndpoints(GameTestHelper h) {
        var level=h.getLevel();
        var radii=List.of(3.0,.6,.01);
        for(int i=0;i<radii.size();i++) {
            var player=TeleportGameTests.player(h,"BoxHit"+i);
            var origin=h.absolutePos(new BlockPos(3,14+i*9,3));
            player.setPos(origin.west(6).getCenter());
            var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.BLOCK_RANGE,0,0);
            range=((BlockRangeNode)range.kind().definition()).configure(range,radii.get(i));
            var box=new PathAbilityDesign.Node("box",SrpsAbilityNodes.BOX_SELECT,0,0);
            configureImpact(player,SrpsPaths.TRAILBLAZE,List.of(range,box),List.of(
                new PathAbilityDesign.Edge("root.0","range"),new PathAbilityDesign.Edge("range","box")));
            level.setBlockAndUpdate(origin,Blocks.COPPER_BLOCK.defaultBlockState());
            var corner=Vec3.atLowerCornerOf(origin).add(.05,2,.94);
            spawnEnergy(player,corner,new Vec3(0,-2,0),4,1).tick();
            var first=origin.east(4).above(2);
            spawnEnergy(player,first.getCenter(),Vec3.ZERO,.1,0).tick();
            h.assertTrue(level.isEmptyBlock(origin) && level.getBlockState(first).is(Blocks.COPPER_BLOCK),"surface_hit_selected_radius_"+i);
            var second=first.above(3);
            var endpoint=Vec3.atLowerCornerOf(second).add(.04,.07,.91);
            spawnEnergy(player,endpoint,Vec3.ZERO,.1,0).tick();
            h.assertTrue(level.isEmptyBlock(first) && level.getBlockState(second).is(Blocks.COPPER_BLOCK),"off_center_air_endpoint_moves_selection_"+i);
            var floor=second.east(3);
            level.setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());
            spawnEnergy(player,floor.above(2).getCenter(),new Vec3(0,-3,0),1,0).tick();
            h.assertTrue(level.getBlockState(floor).is(Blocks.STONE) && level.getBlockState(floor.above()).is(Blocks.COPPER_BLOCK)
                && level.isEmptyBlock(second),"direct_ground_hit_lands_selection_on_top_"+i);
        }
        h.succeed();
    }

    @GameTest(template="empty",batch="preservation_terrain",timeoutTicks=50)
    public static void preservationRangeReportsSelectionAndBlockedMoves(GameTestHelper h) {
        var level=h.getLevel();
        var messages=new ArrayList<Component>();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BoxRangeEight")) {
            @Override public boolean hasDisconnected() {return false;}
            @Override public void displayClientMessage(Component message,boolean overlay) {if(overlay)messages.add(message);}
        };
        var origin=h.absolutePos(new BlockPos(4,42,4));
        player.setNoGravity(true);player.setPos(origin.north(5).getCenter());level.addNewPlayer(player);
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.BLOCK_RANGE,0,0);
        range=((BlockRangeNode)range.kind().definition()).configure(range,8.0);
        var box=new PathAbilityDesign.Node("box",SrpsAbilityNodes.BOX_SELECT,0,0);
        configureImpact(player,SrpsPaths.PRESERVATION,List.of(range,box),List.of(
            new PathAbilityDesign.Edge("root.0","range"),new PathAbilityDesign.Edge("range","box")));
        var leaves=Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
        var selected=new LinkedHashMap<BlockPos,BlockState>();
        for(var at:BlockPos.betweenClosed(origin.offset(-3,-1,-3),origin.offset(3,0,3))) {
            var state=at.equals(origin)?Blocks.BIRCH_LOG.defaultBlockState():leaves;
            selected.put(at.immutable(),state);level.setBlockAndUpdate(at,state);
        }
        var grass=origin.below(7);
        level.setBlockAndUpdate(grass.below(),Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(grass,Blocks.SHORT_GRASS.defaultBlockState());
        selected.put(grass,level.getBlockState(grass));
        var start=origin.above(6).getCenter();
        var airShot=spawnEnergy(player,start,new Vec3(0,3,0),1,0);
        for(int i=0;i<12 && !airShot.isRemoved();i++)airShot.tick();
        h.assertTrue(messages.contains(Texts.component("srps.node.box_select.empty")),"empty_air_reports_no_blocks");
        var shot=spawnEnergy(player,origin.above(2).getCenter(),new Vec3(0,-3,0),1,0);
        shot.tick();
        h.assertTrue(Collections.frequency(messages,Texts.component("srps.node.box_select.captured",selected.size()))==1,"full_radius_reports_entire_canopy_once");
        var blocked=origin.above(45);
        var obstacles=BlockPos.withinManhattanStream(blocked,8,8,8).takeWhile(pos -> pos.distManhattan(blocked)<=8).map(BlockPos::immutable).toList();
        for(var pos:obstacles)level.setBlock(pos,Blocks.STONE.defaultBlockState(),Block.UPDATE_CLIENTS);
        h.runAfterDelay(2,() -> {
            selected.replaceAll((pos,state) -> level.getBlockState(pos));
            spawnEnergy(player,blocked.getCenter(),Vec3.ZERO,.1,0).tick();
            h.assertTrue(messages.contains(Texts.component("srps.node.box_select.kept",selected.size(),
                Texts.component("srps.node.box_select.occupied",Blocks.STONE.getName()))),"blocked_air_destination_names_obstacle");
            h.assertTrue(selected.entrySet().stream().allMatch(e -> level.getBlockState(e.getKey())==e.getValue()),"blocked_move_keeps_all_sources");
            for(var pos:obstacles)level.removeBlock(pos,false);
            var suspended=origin.above(23);
            spawnEnergy(player,suspended.getCenter(),Vec3.ZERO,.1,0).tick();
            h.assertTrue(messages.contains(Texts.component("srps.node.box_select.moved",selected.size())),"plant_at_selection_edge_allows_whole_move");
            h.assertTrue(level.isEmptyBlock(grass) && level.isEmptyBlock(grass.above(23)) && level.getBlockState(grass.below()).is(Blocks.DIRT),
                "unsupported_grass_resolves_at_destination_without_taking_soil");
            selected.remove(grass);
            h.assertTrue(selected.entrySet().stream().allMatch(e -> level.isEmptyBlock(e.getKey())
                && level.getBlockState(e.getKey().above(23)).is(e.getValue().getBlock())),"canopy_moves_even_when_grass_loses_support");
            var flight=spawnEnergy(player,start.add(12,0,0),new Vec3(0,3,0),1,0);
            for(int i=0;i<12 && !flight.isRemoved();i++)flight.tick();
            var offset=flight.blockPosition().subtract(origin);
            h.assertTrue(messages.contains(Texts.component("srps.node.box_select.moved",selected.size())),"retry_reports_moved_count");
            h.assertTrue(selected.entrySet().stream().allMatch(e -> level.isEmptyBlock(e.getKey())
                && level.isEmptyBlock(e.getKey().above(23)) && level.getBlockState(e.getKey().offset(offset)).is(e.getValue().getBlock())),"entire_canopy_reaches_actual_air_endpoint");
            player.discard();h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void boxSelectRegeneratesFromCurrentHit(GameTestHelper h) {
        var player=TeleportGameTests.player(h,"BoxCrystal");
        var origin=h.absolutePos(new BlockPos(2,5,2));
        player.setPos(Vec3.atCenterOf(origin.above(3)));
        var value=new PathAbilityDesign.Node("value",SrpsAbilityNodes.EVENT_VALUE,0,0);
        var crystal=new PathAbilityDesign.Node("crystal",SrpsAbilityNodes.AMBER_CREATE,0,0);
        var box=new PathAbilityDesign.Node("box",SrpsAbilityNodes.BOX_SELECT,0,0);
        configureImpact(player,SrpsPaths.PRESERVATION,List.of(value,crystal,box),List.of(new PathAbilityDesign.Edge("root.0","value"),
            new PathAbilityDesign.Edge("value","crystal"),new PathAbilityDesign.Edge("crystal","box")));
        PathData.setLevel(player,SrpsPaths.PRESERVATION,20);
        var level=h.getLevel();var dest=origin.east();
        level.setBlockAndUpdate(origin,Blocks.AIR.defaultBlockState());level.setBlockAndUpdate(dest,Blocks.AIR.defaultBlockState());
        hitPosition(player,origin,2);
        h.assertTrue(level.getBlockEntity(origin) instanceof AmberCrystalBlockEntity,"initial_stack_created");
        hitPosition(player,origin,5);
        h.assertTrue(level.getBlockEntity(origin) instanceof AmberCrystalBlockEntity overlap
            && overlap.expires==level.getGameTime()+100,"same_position_uses_new_duration");
        hitPosition(player,dest,3);
        h.assertTrue(level.isEmptyBlock(origin) && level.getBlockEntity(dest) instanceof AmberCrystalBlockEntity next
            && next.expires==level.getGameTime()+60,"new_position_replaces_previous_generation");
        PathData.setLevel(player,SrpsPaths.PRESERVATION,25);
        player.setXRot(0);player.setYRot(0);
        hitPosition(player,dest,3);
        h.assertTrue(level.getBlockState(dest.west()).is(SrpsBlocks.AMBER_CRYSTAL.get()),"first_wall_runs_east_west");
        player.setYRot(-90);
        hitPosition(player,dest,4);
        h.assertTrue(level.isEmptyBlock(dest.west()) && level.getBlockState(dest.north()).is(SrpsBlocks.AMBER_CRYSTAL.get())
            && level.getBlockState(dest).is(SrpsBlocks.AMBER_CRYSTAL.get()),"overlapping_wall_uses_new_aim");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void skippedSelectionWaitsForMatchingStack(GameTestHelper h) {
        var player=TeleportGameTests.player(h,"BoxWait");
        var level=h.getLevel();
        var origin=h.absolutePos(new BlockPos(2,5,2));
        player.setPos(Vec3.atCenterOf(origin.above(3)));
        var crystal=new PathAbilityDesign.Node("crystal",SrpsAbilityNodes.AMBER_CREATE,0,0);
        var box=new PathAbilityDesign.Node("box",SrpsAbilityNodes.BOX_SELECT,0,0);
        var count=new PathAbilityDesign.Node("count",SrpsAbilityNodes.COUNT,0,0);
        var value=new PathAbilityDesign.Node("value",SrpsAbilityNodes.EVENT_VALUE,0,0);
        configureImpact(player,SrpsPaths.PRESERVATION,List.of(value,crystal,count,box),List.of(new PathAbilityDesign.Edge("root.0","value"),
            new PathAbilityDesign.Edge("value","crystal"),new PathAbilityDesign.Edge("crystal","count"),new PathAbilityDesign.Edge("count","box")));
        int needed=(int)count.setting();
        h.assertTrue(needed>1,"multiple_hits_per_selection");
        PathData.setLevel(player,SrpsPaths.PRESERVATION,20);
        for(int i=1;i<=needed;i++)level.setBlockAndUpdate(origin.east(i),Blocks.AIR.defaultBlockState());
        for(int i=2;i<=needed;i++)level.setBlockAndUpdate(origin.east(needed).south(i-1),Blocks.AIR.defaultBlockState());
        for(int i=1;i<=needed;i++)hitPosition(player,origin.east(i),2);
        var selected=origin.east(needed);
        h.assertTrue(level.getBlockEntity(selected) instanceof AmberCrystalBlockEntity,"matching_stack_produced");
        hitPosition(player,selected,5);
        h.assertTrue(level.getBlockEntity(selected) instanceof AmberCrystalBlockEntity previous
            && previous.expires==level.getGameTime()+40,"rejected_stack_does_not_renew_overlapping_previous_result");
        for(int i=2;i<=needed;i++)hitPosition(player,selected.south(i-1),3);
        h.assertTrue(level.getBlockState(selected.south(needed-1)).is(SrpsBlocks.AMBER_CRYSTAL.get()),"next_stack_created_at_destination");
        h.assertTrue(level.isEmptyBlock(selected),"next_accepted_stack_removes_previous_selection");
        h.succeed();
    }

    @GameTest(template="empty", batch="amber_cluster")
    public static void repeatedParticleHitsSpreadClusterAcrossView(GameTestHelper h) {
        var player = TeleportGameTests.player(h, "EnergyCluster");
        var center = h.absolutePos(new BlockPos(4, 32, 4));
        player.setPos(center.north(5).getCenter());
        player.setYRot(0);
        player.setXRot(0);
        var node = new PathAbilityDesign.Node("cluster", SrpsAbilityNodes.AMBER_CLUSTER, 0, 0);
        var graph = new PathAbilityDesign.Graph(List.of(node), List.of(new PathAbilityDesign.Edge("root.0", "cluster")));
        var requirements = net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.evaluate(
            graph, "root.0", SrpsTriggers.IMAGINARY_ENERGY_HIT, node, true, SrpsPaths.PRESERVATION).required();
        h.assertTrue(requirements.stream().allMatch(p -> p.available() && !p.optional())
            && requirements.stream().map(p -> p.label()).toList().equals(List.of("srps.parameter.energy")),
            "cluster_requires_only_particle_energy");
        var path = SrpsPaths.PRESERVATION;
        configureImpact(player, path, List.of(node), List.of());
        PathAbilitySources.configureRule(player, path, 0, new PathAbilityRule(SrpsTriggers.NONE, List.of()));
        h.assertTrue(PathAbilityCircuits.canConnect(player, path, "root.0", node), "can_wire_before_selecting_trigger");
        PathAbilityCircuits.connectConfigured(player, path, "root.0", node.id(), node);
        h.assertTrue(!PathAbilityCircuits.canConfigureRule(player, path, 0, new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT, List.of())),
            "cluster_rejects_non_particle_source");
        PathAbilitySources.configureRule(player, path, 0, new PathAbilityRule(SrpsTriggers.IMAGINARY_ENERGY_HIT, List.of()));
        PathAbilityCircuits.disconnect(player, path, node.id());
        h.assertTrue(PathAbilityCircuits.canConnect(player, path, "root.0", node), "can_wire_from_particle_trigger");
        PathAbilityCircuits.connectConfigured(player, path, "root.0", node.id(), node);
        spawnEnergy(player, center.getCenter(), Vec3.ZERO, .1, 0).tick();
        h.assertTrue(h.getLevel().getBlockState(center).is(SrpsBlocks.AMBER_CRYSTAL.get()), "expiry_seeds_one_crystal");
        var level = h.getLevel();
        var outside = center.south(13);
        var detached = center.south(12);
        for (var pos : List.of(center, detached, outside)) {
            level.setBlockAndUpdate(pos, SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState());
            ((net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity)level.getBlockEntity(pos)).expires = level.getGameTime()+1;
        }
        for (int i = 0; i < 8; i++) {
            spawnEnergy(player, center.north(2).getCenter(), new Vec3(0, 0, 3), 3, 1).tick();
        }
        int count = 0;
        for (var cell : BlockPos.betweenClosed(center.offset(-8,-8,-2), center.offset(8,8,2))) {
            if (!h.getLevel().getBlockState(cell).is(SrpsBlocks.AMBER_CRYSTAL.get())) continue;
            h.assertTrue(cell.getZ() == center.getZ(), "cluster_stays_in_seed_plane");
            count++;
        }
        h.assertTrue(count == 79, "expected_79_energy_boosted_crystals_observed_" + count);
        for (var pos : List.of(center, detached, outside)) {
            var crystal = (net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity)level.getBlockEntity(pos);
            int expected = pos.equals(outside) ? 1 : pos.equals(center) ? 200 : 120;
            h.assertTrue(crystal.expires == level.getGameTime() + expected, "energy_refresh_and_ten_second_cap");
        }
        for (int distance = 1; distance < 12; distance++) {
            var pos = center.south(distance);
            level.setBlockAndUpdate(pos, SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState());
            ((net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity)level.getBlockEntity(pos)).expires = level.getGameTime()+1;
        }
        var options = (net.luoshu.srps.neoforge.system.path.general.ability.PathGraphNode.Choice)
            node.kind().definition().controls(node).getFirst();
        for (var entry : options.options()) {
            var option = (net.luoshu.srps.neoforge.system.path.general.ability.PathGraphNode.Option)entry;
            var configured = option.update().apply(node);
            var ops = net.minecraft.nbt.NbtOps.INSTANCE;
            var saved = PathAbilityDesign.Node.CODEC.encodeStart(ops,configured).getOrThrow();
            var loaded = PathAbilityDesign.Node.CODEC.parse(ops,saved).getOrThrow();
            h.assertTrue(option.selected().test(loaded), "cluster_mode_round_trip");
            PathAbilityCircuits.connectConfigured(player,path,"root.0",node.id(),loaded);
            spawnEnergy(player, center.north(2).getCenter(), new Vec3(0,0,3),3,1).tick();
        }
        h.assertTrue(((net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity)level.getBlockEntity(outside)).expires
            == level.getGameTime()+200, "connected_wall_outside_radius_receives_cumulative_extension");
        h.succeed();
    }

    @GameTest(template="empty",batch="box_before_growth",timeoutTicks=40)
    public static void boxBeforeGrowthMovesDescendants(GameTestHelper h) {
        moveGrowth(h,true,false);
    }

    @GameTest(template="empty",batch="box_after_growth",timeoutTicks=40)
    public static void boxAfterGrowthMovesDescendants(GameTestHelper h) {
        moveGrowth(h,false,false);
    }

    @GameTest(template="empty",batch="box_during_growth",timeoutTicks=40)
    public static void boxFreezesUnfinishedGrowth(GameTestHelper h) {
        moveGrowth(h,true,true);
    }

    private static void moveGrowth(GameTestHelper h,boolean boxFirst,boolean midGrowth) {
        var level=h.getLevel();
        for(var mode:midGrowth?List.of(AmberCrystalGrowth.Mode.VERTICAL):List.of(AmberCrystalGrowth.Mode.values())) {
            var center=h.absolutePos(new BlockPos(4,24+mode.ordinal()*12,4));
            var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BoxGrowth")) {
                @Override public boolean hasDisconnected() {return false;}
            };
            player.setPos(center.north(5).getCenter());player.setNoGravity(true);level.addNewPlayer(player);
            player.setYRot(0);
            var crystal=new PathAbilityDesign.Node("crystal",SrpsAbilityNodes.AMBER_CREATE,0,0);
            var box=new PathAbilityDesign.Node("box",SrpsAbilityNodes.BOX_SELECT,0,0);
            var growth=new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,0,0);
            growth=((AmberGrowthNode)growth.kind().definition()).configure(growth,new AmberGrowthNode.Settings(midGrowth?5:2,mode));
            var nodes=boxFirst?List.of(crystal,box,growth):List.of(crystal,growth,box);
            configureImpact(player,SrpsPaths.PRESERVATION,nodes,List.of(new PathAbilityDesign.Edge("root.0","crystal"),
                new PathAbilityDesign.Edge("crystal",nodes.get(1).id()),new PathAbilityDesign.Edge(nodes.get(1).id(),nodes.get(2).id())));
            PathData.setLevel(player,SrpsPaths.PRESERVATION,20);
            var neighbor=center.offset(3,2,1);
            var separate=AmberCrystals.create(player,neighbor.getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,Direction.NORTH),1,5).getFirst();
            hitPosition(player,center,1);
            var overlap=mode==AmberCrystalGrowth.Mode.VERTICAL?center.above():center.east();
            var initialId=((AmberCrystalBlockEntity)level.getBlockEntity(center)).id;
            var snapshot=new LinkedHashMap<BlockPos,CompoundTag>();
            var destination=center.south(9);
            h.runAfterDelay(midGrowth?2:8,() -> {
                h.assertTrue(level.getBlockEntity(overlap) instanceof AmberCrystalBlockEntity child && child.grown,"old_stack_grew_"+mode);
                if(midGrowth)h.assertTrue(((AmberCrystalBlockEntity)level.getBlockEntity(overlap)).growth.getInt("waves")>0,"pending_growth_before_move");
                snapshot.putAll(crystalSnapshot(player,center,separate.id));
                if(mode!=AmberCrystalGrowth.Mode.ALGORITHM)
                    h.assertTrue(snapshot.get(BlockPos.ZERO).getUUID("crystal_id").equals(initialId),"original_seed_in_selection_"+mode);
                var blocked=center.west(8);
                var obstacle=blocked.offset(snapshot.keySet().stream().min(Comparator.comparingInt(BlockPos::getY)).orElseThrow());
                level.setBlockAndUpdate(obstacle,Blocks.STONE.defaultBlockState());
                hitPosition(player,blocked,1);
                h.assertTrue(crystalSnapshot(player,blocked.above(),separate.id).equals(snapshot) && level.getBlockState(obstacle).is(Blocks.STONE),
                    "blocked_growth_relocates_whole_shape_"+mode);
                level.removeBlock(obstacle,false);
                hitPosition(player,overlap,1);
                h.assertTrue(crystalSnapshot(player,overlap,separate.id).equals(snapshot),"overlap_preserves_entire_stack_"+mode);
            });
            h.runAfterDelay(10,() -> {
                spawnEnergy(player,destination.getCenter(),Vec3.ZERO,.1,0).tick();
                h.assertTrue(crystalSnapshot(player,destination,separate.id).equals(snapshot),"air_endpoint_preserves_entire_stack_"+mode);
                h.assertTrue(crystalSnapshot(player,overlap,separate.id).isEmpty(),"old_stack_removed_immediately_"+mode);
            });
            h.runAfterDelay(16,() -> {
                h.assertTrue(crystalSnapshot(player,overlap,separate.id).isEmpty(),"old_growth_stays_empty_"+mode);
                h.assertTrue(crystalSnapshot(player,destination,separate.id).equals(snapshot),"moved_stack_does_not_regrow_"+mode);
                h.assertTrue(level.getBlockEntity(neighbor)==separate,"same_owner_unselected_crystal_survives_"+mode);
                player.discard();
            });
        }
        h.runAfterDelay(17,h::succeed);
    }

    private static Map<BlockPos,CompoundTag> crystalSnapshot(ServerPlayer player,BlockPos center,UUID excluded) {
        var level=player.serverLevel();
        var snapshot=new LinkedHashMap<BlockPos,CompoundTag>();
        for(var pos:BlockPos.betweenClosed(center.offset(-4,-4,-4),center.offset(4,4,4))) {
            if(level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal && player.getUUID().equals(crystal.owner) && !excluded.equals(crystal.id)) {
                var tag=crystal.saveWithoutMetadata(level.registryAccess());
                tag.remove("growth");
                snapshot.put(pos.subtract(center),tag);
            }
        }
        return snapshot;
    }

    static void configureImpact(ServerPlayer player, PathType path, List<PathAbilityDesign.Node> nodes,
                                        List<PathAbilityDesign.Edge> edges) {
        PathRewards.unlock(player, path);
        PathData.setLevel(player, path, 100);
        MainPathManager.select(player, path);
        PathData.setImaginaryEnergy(player, 100);
        player.setData(SrpsPathData.NODE_UNLOCKS, nodes.stream()
            .flatMap(node -> PathNodeUnlocks.plan(node.kind()).branches().stream())
            .map(PathNodeUnlocks.Branch::id).collect(Collectors.toUnmodifiableSet()));
        PathAbilityCircuits.applyPreset(player, path, new PathAbilityDesign.Graph(nodes, edges),
            Collections.nCopies(5, new PathAbilityRule(SrpsTriggers.IMAGINARY_ENERGY_HIT, List.of())));
    }

    private static ImaginaryEnergyProjectile spawnEnergy(ServerPlayer player, Vec3 position, Vec3 movement, double energy, double strength) {
        var projectile = new ImaginaryEnergyProjectile(SrpsEntities.IMAGINARY_ENERGY.get(), player.serverLevel());
        projectile.setOwner(player);
        projectile.setPos(position);
        projectile.setDeltaMovement(movement);
        projectile.setEnergy(energy, strength);
        player.serverLevel().addFreshEntity(projectile);
        return projectile;
    }
}
