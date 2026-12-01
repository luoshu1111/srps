package net.luoshu.srps.neoforge.system.skill;

import com.lowdragmc.photon.client.fx.EntityEffectExecutor;
import net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile;
import net.luoshu.srps.neoforge.tools.PhotonExecuter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public enum EnergyProjectileEffect {
    TRAILBLAZE("energy_trailblaze", 0.2, 1.0),
    PRESERVATION("energy_preservation", 0.5, 1.2);

    private final ResourceLocation projectileEffect;
    private final ResourceLocation playerEffect;

    private final double minSize;
    private final double maxSize;

    EnergyProjectileEffect(String id, double minSize, double maxSize) {
        this.minSize = minSize;
        this.maxSize = maxSize;
        projectileEffect = ResourceLocation.fromNamespaceAndPath(id, id);
        playerEffect = ResourceLocation.fromNamespaceAndPath(id + "_player", id);
    }
    public void startOnPlayer(ServerPlayer player, double radius) {
        play(player, playerEffect, radius);
    }

    public void startOnProjectile(ImaginaryEnergyProjectile projectile, double radius) {
        play(projectile, projectileEffect, radius);
    }

    private void play(Entity target, ResourceLocation effect, double radius) {
        double size = Math.clamp(radius, minSize, maxSize);
        PhotonExecuter.EntityFx.execute(target, effect, Vec3.ZERO, Vec3.ZERO, new Vec3(size, size, size),
            0, false, true, EntityEffectExecutor.AutoRotate.NONE);
    }
}
