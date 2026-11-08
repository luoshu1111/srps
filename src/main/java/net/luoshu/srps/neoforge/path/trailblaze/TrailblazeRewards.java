package net.luoshu.srps.neoforge.path.trailblaze;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import net.luoshu.srps.neoforge.path.general.data.PathHistory;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.PathType;

import net.luoshu.srps.neoforge.initial.SrpsItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 开拓命途记录个人新群系、新维度及清晨持票奖励。
public final class TrailblazeRewards {
    private TrailblazeRewards() {}
    public static void register(IEventBus bus) {
        bus.addListener(TrailblazeRewards::login);
        bus.addListener(TrailblazeRewards::dimension);
        bus.addListener(TrailblazeRewards::tick);
    }
    private static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            PathRewards.first(player, "trailblaze/dimensions", player.level().dimension().location().toString());
    }
    private static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && PathRewards.first(player,
            "trailblaze/dimensions", event.getTo().location().toString())) {
            PathRewards.grant(player, PathType.TRAILBLAZE, 600);
            PathRewards.unlock(player, PathType.TRAILBLAZE);
        }
    }
    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        if (player.tickCount % 5 == 0) {
            player.level().getBiome(player.blockPosition()).unwrapKey().ifPresent(key -> {
                if (PathRewards.first(player, "trailblaze/biomes", key.location().toString())) {
                    PathRewards.grant(player, PathType.TRAILBLAZE, 50);
                    PathRewards.unlock(player, PathType.TRAILBLAZE);
                }
            });
        }
        long time = player.server.overworld().getDayTime();
        if (time < 0 || time % 24000 >= 20 || !player.getInventory().contains(new ItemStack(SrpsItems.STAR_RAIL_TICKET.get()))) return;
        PathHistory history = player.getData(SrpsPathData.HISTORY);
        long day = time / 24000;
        if (history.counter("trailblaze/ticket_day") >= day) return;
        player.setData(SrpsPathData.HISTORY, history.withCounter("trailblaze/ticket_day", day));
        PathRewards.grant(player, PathType.TRAILBLAZE, 10);
    }
}
