package net.luoshu.srps.neoforge.system.path.trailblaze;

import com.lowdragmc.photon.client.fx.EntityEffectExecutor;
import net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile;
import net.luoshu.srps.neoforge.tools.PhotonExecuter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public final class TrailblazeEnergyTrail {
    private static final ResourceLocation EFFECT = ResourceLocation.fromNamespaceAndPath("energy_trailblaze", "energy_trailblaze");

    private TrailblazeEnergyTrail() {}

    public static void start(ImaginaryEnergyProjectile projectile, double radius) {
        double size = Math.clamp(radius, 0.2, 1.0);
        PhotonExecuter.EntityFx.execute(projectile, EFFECT, Vec3.ZERO, Vec3.ZERO, new Vec3(size, size, size),
            0, false, false, EntityEffectExecutor.AutoRotate.NONE);
    }
}
