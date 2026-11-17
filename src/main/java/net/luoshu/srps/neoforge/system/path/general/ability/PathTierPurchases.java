package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsSounds;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid="srps")
public final class PathTierPurchases {
    public static final int DURATION=30;
    public interface Target {
        boolean available(Player player,PathType path);
        void purchase(ServerPlayer player,PathType path);
        Component label();
    }
    private static final Map<ServerPlayer,Hold> holds=new HashMap<>();
    private static final class Hold {
        final PathType path;
        final Target target;
        final String token;
        final long start,level;
        final AbstractContainerMenu menu;
        final ServerLevel world;
        final Optional<PathType> primary;
        final Set<String> owned;
        long heartbeat;

        Hold(ServerPlayer player,PathType path,Target target,String token) {
            this.path=path;this.target=target;this.token=token;
            level=PathData.getLevel(player,path);
            world=player.serverLevel();menu=player.containerMenu;
            start=heartbeat=world.getGameTime();
            primary=PathData.get(player).selection().primary();owned=PathNodeUnlocks.owned(player);
        }
    }
    private PathTierPurchases() {}
    public static void begin(ServerPlayer player,PathType path,Target target,String token) {
        var previous=holds.get(player);
        if(previous!=null && previous.token.equals(token))return;
        holds.remove(player);
        if(token.isEmpty() || token.length()>64 || player.containerMenu==player.inventoryMenu || !player.isAlive() || player.isSpectator()
            || !target.available(player,path))
            throw Texts.error("srps.node_unlock.purchase_unavailable");
        holds.put(player,new Hold(player,path,target,token));
    }
    public static void heartbeat(ServerPlayer player,String token) {
        var hold=holds.get(player);
        if(hold==null || !hold.token.equals(token))return;
        long now=player.serverLevel().getGameTime();
        if(now-hold.heartbeat>8)holds.remove(player);
        else hold.heartbeat=now;
    }
    public static void cancel(ServerPlayer player,String token) {
        var hold=holds.get(player);
        if(hold!=null && hold.token.equals(token))holds.remove(player);
    }
    public static int progress(ServerPlayer player,Target target) {
        var hold=holds.get(player);
        return hold==null || hold.target!=target?0:(int)Math.clamp(hold.world.getGameTime()-hold.start,0,DURATION);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)holds.remove(player);
    }
    @SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {holds.clear();}
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        var hold=holds.get(player);
        if(hold==null)return;
        long now=player.serverLevel().getGameTime();
        if(now-hold.heartbeat>8 || player.containerMenu!=hold.menu || !hold.menu.stillValid(player) || hold.world!=player.serverLevel()
            || !player.isAlive() || player.isSpectator() || !PathData.get(player).selection().primary().equals(hold.primary)
            || PathData.getLevel(player,hold.path)!=hold.level || !hold.owned.equals(PathNodeUnlocks.owned(player)) || !hold.target.available(player,hold.path)) {
            holds.remove(player);return;
        }
        if(now-hold.start<DURATION)return;
        holds.remove(player);
        hold.target.purchase(player,hold.path);
        player.playNotifySound(SrpsSounds.CHARGING_END.get(),SoundSource.PLAYERS,1,1);
        player.displayClientMessage(hold.target.label(),true);
    }
}
