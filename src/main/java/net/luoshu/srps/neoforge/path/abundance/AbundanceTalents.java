package net.luoshu.srps.neoforge.path.abundance;

import java.util.Map;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.gameplay.PathTasks;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.path.general.talent.PathDetectorTalents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 丰饶在脱战后短时恢复，并在有效治疗发生后刷新检测窗口。
// @EventBusSubscriber(modid="srps")
public final class AbundanceTalents {
    private static final Map<ServerPlayer,Long> LAST_HIT=new WeakHashMap<>();
    private AbundanceTalents() {}
    public static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && PathData.getLevel(player,PathType.ABUNDANCE)>=10
            && PathGrowth.isActive(PathData.get(player),PathType.ABUNDANCE);
    }
    public static void attacked(ServerPlayer player) {LAST_HIT.put(player,PathRewards.time(player));}
    @SubscribeEvent(priority=EventPriority.LOWEST,receiveCanceled=true)
    public static void hit(LivingIncomingDamageEvent event) {
        if(event.getEntity() instanceof ServerPlayer player && event.getAmount()>0 && eligible(player))attacked(player);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void healed(LivingHealEvent event) {
        if(net.luoshu.srps.neoforge.path.general.talent.ExclusiveTalents.isSecondary())return;
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        float missing=player.getMaxHealth()-player.getHealth();
        if(missing<=0)return;
        PathTasks.later(() -> {
            if(!event.isCanceled() && Float.isFinite(event.getAmount()) && event.getAmount()>0)
                PathDetectorTalents.detected(player,PathType.ABUNDANCE);
        });
    }
    public static void refresh(ServerPlayer player) {
        if(!eligible(player)) {LAST_HIT.remove(player);return;}
        long now=PathRewards.time(player),last=LAST_HIT.computeIfAbsent(player,p -> now);
        if(player.getHealth()>=player.getMaxHealth() || now-last<200)return;
        int amplifier=now-last>=400?1:0;
        var previous=player.getEffect(MobEffects.REGENERATION);
        if(previous==null || previous.getAmplifier()<amplifier || previous.getAmplifier()==amplifier && previous.getDuration()<40)
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION,60,amplifier,false,true,true));
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(event.getEntity() instanceof ServerPlayer player)refresh(player);
    }
}
