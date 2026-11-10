package net.luoshu.srps.neoforge.system.path.nihility;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;

// 虚无命途按指定进度发奖并开启。
public final class NihilityRewards {
    private NihilityRewards() {}
    public static void register(IEventBus bus) { bus.addListener(NihilityRewards::advancement); }
    private static void advancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        String id = event.getAdvancement().id().toString();
        if ((id.equals("minecraft:adventure/avoid_vibration") || id.equals("minecraft:story/enter_the_end"))
            && PathRewards.first(player, "nihility/advancements", id)) {
            PathRewards.grant(player, SrpsPaths.NIHILITY, 50);
            PathRewards.unlock(player, SrpsPaths.NIHILITY);
        }
    }
}
