package net.luoshu.srps.neoforge.path.voracity;

import java.util.Map;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.path.general.talent.PathDetectorTalents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 贪饕允许满饱食度进食，并将完成的饮食与蛋糕食用计入检测。
// @EventBusSubscriber(modid="srps")
public final class VoracityTalents {
    private static final Map<ServerPlayer,Integer> CAKE_COUNT=new WeakHashMap<>();
    private VoracityTalents() {}
    public static boolean canAlwaysEat(Player player) {
        return player.isAlive() && !player.isSpectator() && PathData.getLevel(player,PathType.VORACITY)>=10
            && PathGrowth.isActive(PathData.get(player),PathType.VORACITY);
    }
    @SubscribeEvent public static void consumed(LivingEntityUseItemEvent.Finish event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        var animation=event.getItem().getUseAnimation();
        if(animation==UseAnim.EAT || animation==UseAnim.DRINK || event.getItem().getFoodProperties(player)!=null)
            PathDetectorTalents.detected(player,PathType.VORACITY);
    }
    @SubscribeEvent public static void cake(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        if(!PathDetectorTalents.eligible(player,PathType.VORACITY)) {CAKE_COUNT.remove(player);return;}
        int count=player.getStats().getValue(Stats.CUSTOM.get(Stats.EAT_CAKE_SLICE));
        Integer previous=CAKE_COUNT.put(player,count);
        if(previous!=null && count>previous)PathDetectorTalents.detected(player,PathType.VORACITY);
    }
}
