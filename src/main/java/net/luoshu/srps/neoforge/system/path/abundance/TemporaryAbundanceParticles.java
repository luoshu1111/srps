package net.luoshu.srps.neoforge.system.path.abundance;

import net.luoshu.srps.neoforge.registry.SrpsParticles;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

// 临时借用 aPGCZ 丰饶粒子按累计侵蚀播放，后续删除本类及配套注册、客户端粒子和贴图。
public final class TemporaryAbundanceParticles {
    private TemporaryAbundanceParticles() {}
    public static int interval(double points,boolean terminal) {
        return interval(AbundanceErosion.stage(points,terminal));
    }
    public static void tick(ServerPlayer player,ErosionState state) {
        emit(player,interval(state.points(),state.terminal()));
    }
    public static int mobInterval(double points) {
        return interval(MobErosion.stage(points));
    }
    private static int interval(int stage) {return switch(stage) {case 1 -> 80;case 2 -> 3;case 3 -> 2;case 4 -> 1;default -> 0;};}
    public static void tick(LivingEntity entity) {
        emit(entity,mobInterval(MobErosion.points(entity)));
    }
    private static void emit(LivingEntity entity,int interval) {
        if(!(entity.level() instanceof ServerLevel level) || !entity.isAlive() || entity.isSpectator()
            || interval==0 || entity.tickCount%interval!=0)return;
        var random=entity.getRandom();
        int count=interval==80?1+random.nextInt(2):1;
        for(int index=0;index<count;index++) {
            double angle=random.nextDouble()*Math.PI*2,radius=entity.getBbWidth()*.5+.25;
            level.sendParticles(SrpsParticles.TEMPORARY_MARA.get(),
                entity.getX()+Math.cos(angle)*radius,entity.getY()+entity.getBbHeight()*Mth.nextDouble(random,.25,.85),entity.getZ()+Math.sin(angle)*radius,
                1,0,0,0,.1);
        }
    }
}
