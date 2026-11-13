package net.luoshu.srps.neoforge.system.path.abundance;

import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityExecution;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

// 每次接口独立分摊侵蚀，立即输出已知转移量并在后续分支结束后补足。
public final class ErosionTransfer implements java.util.function.DoubleConsumer {
    private final ServerPlayer player;
    private final List<Share> shares=new ArrayList<>();
    private double multiplier=-1;
    private static final class Share {
        final List<LivingEntity> targets;
        final double fraction;
        final double[] paid;
        Share(List<LivingEntity> targets,double fraction) {this.targets=targets;this.fraction=fraction;paid=new double[targets.size()];}
    }
    public ErosionTransfer(ServerPlayer player) {this.player=player;}
    @Override public void accept(double raw) {settle(raw);}
    public static boolean accepts(ServerPlayer player,Entity entity) {
        return entity instanceof LivingEntity && entity!=player && entity.isAlive() && !entity.isSpectator() && !entity.isInvulnerable()
            && entity.level()==player.level() && (!(entity instanceof ServerPlayer other) || PathAbilityExecution.canHarm(player,other));
    }
    public double add(List<Entity> targets,double ratio,double knownRaw) {
        if(!Double.isFinite(ratio) || ratio<-.2 || ratio>.9)throw new IllegalArgumentException("转移比例无效");
        var living=targets.stream().filter(target -> accepts(player,target)).map(target -> (LivingEntity)target).distinct().toList();
        if(living.isEmpty())throw new IllegalArgumentException("侵蚀转移需要其他存活生物");
        if(multiplier<0)multiplier=AbundanceErosion.snapshot(player).multiplier();
        double fraction=ratio<0?ratio:ratio*Math.max(0,1-shares.stream().mapToDouble(prior -> prior.fraction).sum());
        var share=new Share(living,fraction);shares.add(share);
        return fraction<0?knownRaw*multiplier*fraction:distribute(share,knownRaw*multiplier*fraction);
    }
    public void settle(double raw) {
        double remaining=raw*multiplier;
        for(var share:shares) {
            if(share.fraction<0)remaining-=raw*multiplier*share.fraction;
            else remaining-=distribute(share,raw*multiplier*share.fraction);
        }
        if(multiplier>0)AbundanceErosion.add(player,Math.max(0,remaining)/multiplier,multiplier);
        else AbundanceErosion.add(player,raw,0);
    }
    private double distribute(Share share,double amount) {
        double each=amount/share.targets.size();
        for(int index=0;index<share.targets.size();index++) {
            var target=share.targets.get(index);
            if(!accepts(player,target))continue;
            double pending=Math.max(0,each-share.paid[index]);
            if(pending==0)continue;
            if(target instanceof ServerPlayer receiver) {
                double accepted=Math.min(pending,ErosionState.MAX_POINTS-AbundanceErosion.syncLevel(receiver).points());
                AbundanceErosion.receive(receiver,accepted);share.paid[index]+=accepted;
            } else share.paid[index]+=MobErosion.add(target,pending);
        }
        return java.util.Arrays.stream(share.paid).sum();
    }
}
