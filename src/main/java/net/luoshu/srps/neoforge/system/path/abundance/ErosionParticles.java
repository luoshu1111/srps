package net.luoshu.srps.neoforge.system.path.abundance;

import com.lowdragmc.photon.command.BlockEffectCommand;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.util.Mth;

// 按侵蚀档位在周身随机位置播放 Photon 特效。
public final class ErosionParticles {
    private static final ResourceLocation ID = ResourceLocation.parse("eff_yx_idle:eff_yx_idle");
    private static final WeakHashMap<ServerPlayer,Budget> BUDGETS=new WeakHashMap<>();
    static final class Budget {
        private long tick=Long.MIN_VALUE;
        private int remaining;
        int take(long now,int requested) {
            if(tick!=now) {tick=now;remaining=4;}
            int amount=Math.min(remaining,requested);remaining-=amount;return amount;
        }
    }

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
        if (!entity.isAlive() || entity.isSpectator() || interval == 0
            || Math.floorMod(level.getGameTime()+entity.getId(),interval)!=0) return;
        var random = entity.getRandom();
        for(var player:level.players()) {
            double distance=player.distanceToSqr(entity);
            if(distance>1024)continue;
            int amount=BUDGETS.computeIfAbsent(player,key -> new Budget()).take(level.getGameTime(),distance>144?1:count(stage));
            for (int index = 0; index < amount; index++) {
                double angle = random.nextDouble() * Math.PI * 2;
                double radius = entity.getBbWidth() * .5 + Mth.nextDouble(random, .1, .35);
                var position = entity.position().add(Math.cos(angle) * radius,
                    entity.getBbHeight() * Mth.nextDouble(random, .25, .85), Math.sin(angle) * radius);
                var anchor=BlockPos.containing(position);
                if(!level.isLoaded(anchor))continue;
                var effect=new BlockEffectCommand();effect.setLocation(ID);effect.setPos(anchor);
                effect.setOffset(position.subtract(Vec3.atCenterOf(anchor)));effect.setRotation(Vec3.ZERO);effect.setScale(new Vec3(1,1,1));
                effect.setDelay(0);effect.setForcedDeath(false);effect.setAllowMulti(true);effect.setCheckState(false);
                PacketDistributor.sendToPlayer(player,effect);
            }
        }
    }
}
