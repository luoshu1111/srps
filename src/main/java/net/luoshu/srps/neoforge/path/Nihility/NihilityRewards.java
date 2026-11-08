package net.luoshu.srps.neoforge.path.nihility;

import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.PathType;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;

// 虚无命途按指定进度和灵药服用发奖并开启。
public final class NihilityRewards {
    private NihilityRewards() {}
    public static void register(IEventBus bus) { bus.addListener(NihilityRewards::advancement); }
    private static void advancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        String id = event.getAdvancement().id().toString();
        if ((id.equals("minecraft:adventure/avoid_vibration") || id.equals("minecraft:story/enter_the_end"))
            && PathRewards.first(player, "nihility/advancements", id)) {
            PathRewards.grant(player, PathType.NIHILITY, 50);
            PathRewards.unlock(player, PathType.NIHILITY);
        }
    }
    public static void panaceaConsumed(ServerPlayer player) {
        PathRewards.grant(player, PathType.NIHILITY, 15);
        PathRewards.unlock(player, PathType.NIHILITY);
    }
}
