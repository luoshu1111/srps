package net.luoshu.srps.neoforge.path.hunt;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.path.general.talent.PathDetectorTalents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 巡猎按目标分别累计攻防命中，并保留一分钟的多目标追猎标记。
// @EventBusSubscriber(modid="srps")
public final class HuntTalents {
    public static final int HIT_WINDOW_TICKS=200;
    public static final int MARK_DURATION_TICKS=1200;
    private static final Map<ServerPlayer,State> STATES=new WeakHashMap<>();
    private record Hits(int count,long lastHit) {}
    private static final class State {
        final ResourceKey<Level> dimension;
        final Map<UUID,Hits> dealt=new HashMap<>();
        final Map<UUID,Hits> received=new HashMap<>();
        final Map<UUID,Long> marks=new HashMap<>();
        State(ResourceKey<Level> dimension) {this.dimension=dimension;}
    }
    private HuntTalents() {}
    public static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && PathData.getLevel(player,PathType.HUNT)>=10
            && PathGrowth.isActive(PathData.get(player),PathType.HUNT);
    }
    private static State state(ServerPlayer player) {
        var state=STATES.get(player);
        if(state==null || state.dimension!=player.level().dimension()) {
            state=new State(player.level().dimension());STATES.put(player,state);
        }
        return state;
    }
    public static void clear(ServerPlayer player) {STATES.remove(player);}
    private static boolean validTarget(ServerPlayer player,UUID id) {
        var target=player.serverLevel().getEntity(id);
        return target instanceof LivingEntity living && target!=player && living.isAlive() && !target.isRemoved();
    }
    public static Map<UUID,Long> markedTargets(ServerPlayer player) {
        if(!eligible(player)) {clear(player);return Map.of();}
        var state=state(player);long now=PathRewards.time(player);
        state.marks.entrySet().removeIf(entry -> entry.getValue()<=now || !validTarget(player,entry.getKey()));
        state.dealt.entrySet().removeIf(entry -> now-entry.getValue().lastHit()>=HIT_WINDOW_TICKS || !validTarget(player,entry.getKey()));
        state.received.entrySet().removeIf(entry -> now-entry.getValue().lastHit()>=HIT_WINDOW_TICKS || !validTarget(player,entry.getKey()));
        return Map.copyOf(state.marks);
    }
    private static void hit(ServerPlayer player,LivingEntity target,boolean outgoing) {
        if(!eligible(player) || target==player || !target.isAlive() || target.level()!=player.level())return;
        var state=state(player);long now=PathRewards.time(player);UUID id=target.getUUID();
        var counters=outgoing?state.dealt:state.received;
        var before=counters.get(id);
        int count=before==null || now-before.lastHit()>=HIT_WINDOW_TICKS?1:before.count()+1;
        if(count>=3) {counters.remove(id);state.marks.put(id,now+MARK_DURATION_TICKS);}
        else counters.put(id,new Hits(count,now));
    }
    @SubscribeEvent
    public static void damage(LivingDamageEvent.Post event) {
        if(!(event.getNewDamage()>0) || !Float.isFinite(event.getNewDamage()))return;
        var victim=event.getEntity();var attacker=event.getSource().getEntity();
        if(attacker==null || attacker==victim)return;
        if(attacker instanceof ServerPlayer player) {
            PathDetectorTalents.detected(player,PathType.HUNT);
            hit(player,victim,true);
        }
        if(victim instanceof ServerPlayer player && attacker instanceof LivingEntity living)hit(player,living,false);
    }
    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if(event.getEntity() instanceof ServerPlayer player)markedTargets(player);
    }
    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)clear(player);
    }
    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)clear(player);
    }
}
