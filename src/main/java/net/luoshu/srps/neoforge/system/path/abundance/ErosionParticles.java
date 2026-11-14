package net.luoshu.srps.neoforge.system.path.abundance;

import net.luoshu.srps.neoforge.tools.PhotonExecuter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.util.Mth;

// 按侵蚀档位在周身随机位置播放 Photon 特效。
public final class ErosionParticles {
    private static final ResourceLocation ID = ResourceLocation.parse("eff_yx_idle:eff_yx_idle");

    private ErosionParticles() {}

    public static int interval(double points, boolean terminal) {
        return interval(AbundanceErosion.stage(points, terminal));
    }

    public static int interval(int stage) {
        return switch (stage) {
            case 1, 2 -> 80;
            case 3 -> 40;
            case 4 -> 20;
            default -> 0;
        };
    }

    public static int count(double points, boolean terminal) {
        return count(AbundanceErosion.stage(points, terminal));
    }

    public static int count(int stage) {
        return switch (stage) {
            case 1 -> 2;
            case 2 -> 4;
            case 3, 4 -> 3;
            default -> 0;
        };
    }

    public static void tick(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        int stage = MobErosion.stage(entity);
        int interval = interval(stage);
        if (!entity.isAlive() || entity.isSpectator() || interval == 0 || entity.tickCount % interval != 0) return;
        var random = entity.getRandom();
        for (int index = 0; index < count(stage); index++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double radius = entity.getBbWidth() * .5 + Mth.nextDouble(random, .1, .35);
            var position = entity.position().add(Math.cos(angle) * radius,
                entity.getBbHeight() * Mth.nextDouble(random, .25, .85), Math.sin(angle) * radius);
            PhotonExecuter.WorldFx.execute(level, ID, position);
        }
    }
}
