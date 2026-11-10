package net.luoshu.srps.neoforge.system.path.general.gameplay;

import java.util.IdentityHashMap;
import java.util.Map;
import net.luoshu.srps.neoforge.system.path.hunt.HuntRewards;
import net.luoshu.srps.neoforge.system.path.preservation.PreservationRewards;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.raid.Raid;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

// 跟踪玩家附近袭击的胜利，并向原版认定的英雄分别派发命途通知。
public final class RaidVictoryTracking {
    private static final Map<Raid, String> RAIDS = new IdentityHashMap<>();
    private RaidVictoryTracking() {}
    public static void observe(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0) return;
        Raid raid = player.serverLevel().getRaidAt(player.blockPosition());
        if (raid != null) RAIDS.putIfAbsent(raid, player.level().dimension().location() + "/" + raid.getId());
    }
    public static void tick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 0) return;
        var iterator = RAIDS.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Raid raid = entry.getKey();
            if (raid.isVictory()) {
                var heroes = raid.save(new CompoundTag()).getList("HeroesOfTheVillage", Tag.TAG_INT_ARRAY);
                for (Tag tag : heroes) {
                    ServerPlayer player = event.getServer().getPlayerList().getPlayer(NbtUtils.loadUUID(tag));
                    if (player != null) {
                        HuntRewards.raidWon(player, entry.getValue());
                        PreservationRewards.raidWon(player, entry.getValue());
                    }
                }
                iterator.remove();
            } else if (raid.isOver() || !raid.isActive()) iterator.remove();
        }
    }
    public static void stopped(ServerStoppedEvent event) { RAIDS.clear(); }
}
