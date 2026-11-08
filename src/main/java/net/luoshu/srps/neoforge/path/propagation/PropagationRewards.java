package net.luoshu.srps.neoforge.path.propagation;

import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.gameplay.PathTasks;
import net.luoshu.srps.neoforge.path.general.PathType;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;

// 繁育命途只在出生成功后向喂食者发放奖励。
public final class PropagationRewards {
    private PropagationRewards() {}
    public static void register(IEventBus bus) { bus.addListener(EventPriority.LOWEST, PropagationRewards::birth); }
    private static void birth(BabyEntitySpawnEvent event) {
        if (!(event.getCausedByPlayer() instanceof ServerPlayer player)) return;
        PathTasks.later(() -> {
            if (!event.isCanceled() && event.getChild() != null && event.getChild().isAddedToLevel()) born(player);
        });
    }
    public static void born(ServerPlayer player) {
        PathRewards.grant(player, PathType.PROPAGATION, 5);
        PathRewards.unlock(player, PathType.PROPAGATION);
    }
}
