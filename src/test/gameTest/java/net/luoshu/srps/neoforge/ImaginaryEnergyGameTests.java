package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile;
import net.luoshu.srps.neoforge.registry.SrpsEntities;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyRelease;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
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
        h.assertTrue(shots.size() == 6, "saved_radius_creates_a_batch");
        for (var shot : shots) {
            h.assertTrue(shot.remainingEnergy() == 2, "saved_initial_energy");
            h.assertTrue(Math.abs(shot.getDeltaMovement().length() - 1) < 1e-6, "saved_initial_speed");
        }
        ImaginaryEnergyRelease.setHeld(player, false);
        player.tickCount = 3;
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 4, "release_stops_firing");
        ImaginaryEnergyRelease.setHeld(player, true);
        player.tickCount = 4;
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 0, "second_shot_exhausts_energy");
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
}
