package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile;
import net.luoshu.srps.neoforge.registry.SrpsEntities;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyRelease;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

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
        PathData.setMaxImaginaryEnergy(player, 10);
        PathData.setImaginaryEnergy(player, 2);
        player.tickCount = 1;
        ImaginaryEnergyRelease.setHeld(player, true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 1, "first_shot_spends_energy");
        player.tickCount = 2;
        ImaginaryEnergyRelease.setHeld(player, false);
        player.tickCount = 6;
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 1, "release_stops_firing");
        ImaginaryEnergyRelease.setHeld(player, true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 0, "second_shot_exhausts_energy");
        PathData.setImaginaryEnergy(player, 3);
        player.tickCount = 11;
        ImaginaryEnergyRelease.setHeld(player, true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 3, "heartbeat_does_not_restart_exhausted_release");
        ImaginaryEnergyRelease.setHeld(player, false);
        ImaginaryEnergyRelease.setHeld(player, true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 2, "new_press_restarts_release");
        player.tickCount = 42;
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertTrue(PathData.getImaginaryEnergy(player) == 2, "missing_heartbeat_stops_firing");
        ImaginaryEnergyRelease.setHeld(player, false);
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
