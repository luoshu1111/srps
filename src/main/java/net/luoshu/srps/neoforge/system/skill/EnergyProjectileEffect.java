package net.luoshu.srps.neoforge.system.skill;

import com.lowdragmc.photon.client.fx.EntityEffectExecutor;
import net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile;
import net.luoshu.srps.neoforge.tools.PhotonExecuter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public enum EnergyProjectileEffect {
    TRAILBLAZE("energy_trailblaze", 0.2, 1.0),
    PRESERVATION("energy_preservation", 0.5, 1.2);

    private final ResourceLocation effect;

    private final double minSize;
    private final double maxSize;

    EnergyProjectileEffect(String id, double minSize, double maxSize) {
        this.minSize = minSize;
        this.maxSize = maxSize;
        effect = ResourceLocation.fromNamespaceAndPath(id, id);
    }
    public void start(ImaginaryEnergyProjectile projectile, double radius) {
        double size = Math.clamp(radius, minSize, maxSize);
        PhotonExecuter.EntityFx.execute(projectile, effect, Vec3.ZERO, Vec3.ZERO, new Vec3(size, size, size),
            0, false, true, EntityEffectExecutor.AutoRotate.NONE);
    }
}
