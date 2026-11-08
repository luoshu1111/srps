package net.luoshu.srps.neoforge.path.destruction;

import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 毁灭随当前血量刷新短时抗性，不覆盖外部更强的抗性效果。
// @EventBusSubscriber(modid="srps")
public final class DestructionTalents {
    private DestructionTalents() {}
    public static int resistanceAmplifier(float health,float maximum) {
        if(maximum<=0 || health<=0)return -1;
        float ratio=health/maximum;
        return ratio<.3f?2:ratio<.5f?1:ratio<.7f?0:-1;
    }
    public static void refresh(ServerPlayer player) {
        if(!player.isAlive() || player.isSpectator() || PathData.getLevel(player,PathType.DESTRUCTION)<10
            || !PathGrowth.isActive(PathData.get(player),PathType.DESTRUCTION))return;
        int amplifier=resistanceAmplifier(player.getHealth(),player.getMaxHealth());
        if(amplifier<0)return;
        var previous=player.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if(previous==null || previous.getAmplifier()<amplifier || previous.getAmplifier()==amplifier && previous.getDuration()<=2)
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,2,amplifier,false,false,true));
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(event.getEntity() instanceof ServerPlayer player)refresh(player);
    }
}
