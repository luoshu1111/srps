package net.luoshu.srps.neoforge.path.general.talent;

import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 服务端累计购买读条只保留一个目标，完成前不预扣点数。
@EventBusSubscriber(modid="srps")
public final class PathTalentPurchases {
    private record Pending(PathType path,AffixType affix,int tier,int owned,long start,long heartbeat,String token,AbstractContainerMenu menu,Optional<PathType> primary,net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {}
    private static final Map<ServerPlayer,Pending> PENDING=new WeakHashMap<>();
    private PathTalentPurchases() {}
    public static void begin(ServerPlayer player,PathType path,AffixType affix,int tier) {
        begin(player,path,affix,tier,UUID.randomUUID().toString());
    }
    public static void begin(ServerPlayer player,PathType path,AffixType affix,int tier,String token) {
        if(token==null || token.length()>64)throw new IllegalArgumentException("无效购买请求");
        var existing=PENDING.get(player);if(existing!=null && existing.token().equals(token))return;
        cancel(player);PathDetectorTalents.validateBulk(player,path,affix,tier);
        if(player.containerMenu==player.inventoryMenu)throw new IllegalArgumentException("请在词条菜单内购买");
        PENDING.put(player,new Pending(path,affix,tier,PathDetectorTalents.unlockedTier(player,path,affix),player.serverLevel().getGameTime(),player.serverLevel().getGameTime(),token,player.containerMenu,PathData.get(player).selection().primary(),player.level().dimension()));
    }
    public static void heartbeat(ServerPlayer player,String token) {
        var p=PENDING.get(player);if(p==null || !p.token().equals(token))return;
        if(player.serverLevel().getGameTime()-p.heartbeat()>8) {cancel(player);return;}
        PENDING.put(player,new Pending(p.path(),p.affix(),p.tier(),p.owned(),p.start(),player.serverLevel().getGameTime(),p.token(),p.menu(),p.primary(),p.dimension()));
    }
    public static void cancel(ServerPlayer player,String token) {var p=PENDING.get(player);if(p!=null && p.token().equals(token))cancel(player);}
    public static void cancel(ServerPlayer player) {PENDING.remove(player);}
    @SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)cancel(player);
    }
    @SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {PENDING.clear();}
    public static int progress(ServerPlayer player,PathType path,AffixType affix,int tier) {
        var p=PENDING.get(player);return p!=null && p.path()==path && p.affix()==affix && p.tier()==tier?(int)Math.clamp((player.serverLevel().getGameTime()-p.start())*1000/30,0,1000):0;
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        var p=PENDING.get(player);if(p==null)return;
        if(player.serverLevel().getGameTime()-p.heartbeat()>8 || player.containerMenu!=p.menu() || !p.menu().stillValid(player) || !player.level().dimension().equals(p.dimension())
            || !PathData.get(player).selection().primary().equals(p.primary()) || PathDetectorTalents.unlockedTier(player,p.path(),p.affix())!=p.owned()) {cancel(player);return;}
        try {PathDetectorTalents.validateBulk(player,p.path(),p.affix(),p.tier());}
        catch(IllegalArgumentException error) {cancel(player);player.displayClientMessage(Component.literal(error.getMessage()),true);return;}
        if(player.serverLevel().getGameTime()-p.start()<30)return;
        cancel(player);
        try {
            PathDetectorTalents.purchaseBulk(player,p.path(),p.affix(),p.tier());
            player.playNotifySound(net.luoshu.srps.neoforge.initial.SrpsSounds.CHARGING_END.get(),net.minecraft.sounds.SoundSource.PLAYERS,1,1);
            player.displayClientMessage(Component.literal("已解锁至 "+p.affix().displayName()+" "+p.affix().tierLabel(p.tier())),true);
        }
        catch(IllegalArgumentException error) {player.displayClientMessage(Component.literal(error.getMessage()),true);}
    }
}
