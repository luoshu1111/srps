package net.luoshu.srps.neoforge.system.path.trailblaze;

import net.luoshu.srps.neoforge.registry.SrpsPaths;

import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 开拓命途记录个人新群系与新维度奖励。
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
            PathRewards.grant(player, SrpsPaths.TRAILBLAZE, 600);
            PathRewards.unlock(player, SrpsPaths.TRAILBLAZE);
        }
    }
    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        if (player.tickCount % 5 == 0) {
            player.level().getBiome(player.blockPosition()).unwrapKey().ifPresent(key -> {
                if (PathRewards.first(player, "trailblaze/biomes", key.location().toString())) {
                    PathRewards.grant(player, SrpsPaths.TRAILBLAZE, 50);
                    PathRewards.unlock(player, SrpsPaths.TRAILBLAZE);
                }
            });
        }
    }
}
