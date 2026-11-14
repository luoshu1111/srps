package net.luoshu.srps.neoforge.system.path.abundance;

import net.luoshu.srps.neoforge.i18n.Texts;
import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityExecution;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class ErosionTransfer implements java.util.function.DoubleConsumer {
    private final ServerPlayer player;
    private final List<Share> shares=new ArrayList<>();
    private double multiplier=-1;
    private double withdrawn;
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
        if(!Double.isFinite(ratio) || ratio<-.4 || ratio>1.6 || !Double.isFinite(knownRaw) || knownRaw<0)throw Texts.error("srps.erosion_transfer.text_2");
        var living=targets.stream().filter(target -> accepts(player,target)).map(target -> (LivingEntity)target).distinct().toList();
        if(living.isEmpty())throw Texts.error("srps.erosion_transfer.text_1");
        if(multiplier<0)multiplier=AbundanceErosion.snapshot(player).multiplier();
        double fraction=ratio<0?ratio:ratio*Math.max(0,1-shares.stream().mapToDouble(prior -> prior.fraction).sum());
        var share=new Share(living,fraction);shares.add(share);
        return fraction<0?knownRaw*multiplier*fraction:distribute(share,knownRaw);
    }
    public void settle(double raw) {
        for(var share:shares)if(share.fraction>0)distribute(share,raw);
        double remaining=gross(raw)+withdrawn-paid();
        if(multiplier>0)AbundanceErosion.add(player,Math.max(0,remaining)/multiplier,multiplier);
        else AbundanceErosion.add(player,raw,0);
    }
    private double gross(double raw) {return raw*multiplier*(1-shares.stream().filter(share -> share.fraction<0).mapToDouble(share -> share.fraction).sum());}
    private double paid() {return shares.stream().mapToDouble(share -> java.util.Arrays.stream(share.paid).sum()).sum();}
    private double distribute(Share share,double raw) {
        double each=raw*multiplier*share.fraction/share.targets.size();
        var current=AbundanceErosion.syncLevel(player);
        double budget=Math.max(0,gross(raw)+withdrawn+Math.max(0,current.points()-current.levelBase())-paid());
        double[] pending=new double[share.targets.size()];double requested=0;
        for(int index=0;index<share.targets.size();index++) {
            var target=share.targets.get(index);
            if(!accepts(player,target))continue;
            double capacity=target instanceof ServerPlayer receiver?ErosionState.MAX_POINTS-AbundanceErosion.syncLevel(receiver).points():MobErosion.MAX_POINTS-MobErosion.points(target);
            pending[index]=Math.min(Math.max(0,each-share.paid[index]),capacity);requested+=pending[index];
        }
        double scale=requested>budget?budget/requested:1;
        for(int index=0;index<share.targets.size();index++) {
            double amount=pending[index]*scale;if(amount<=0)continue;
            var target=share.targets.get(index);
            if(target instanceof ServerPlayer receiver) {
                AbundanceErosion.receive(receiver,amount);share.paid[index]+=amount;
            } else share.paid[index]+=MobErosion.add(target,amount);
        }
        withdrawn+=AbundanceErosion.withdraw(player,Math.max(0,paid()-gross(raw)-withdrawn));
        return java.util.Arrays.stream(share.paid).sum();
    }
}
