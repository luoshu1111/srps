package net.luoshu.srps.neoforge.system.path.erudition;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

public final class EruditionRewards {
    private static final ResourceLocation IRON_TOOLS = ResourceLocation.withDefaultNamespace("story/iron_tools");

    private EruditionRewards() {}

    public static void register(IEventBus bus) {
        bus.addListener(EruditionRewards::advancement);
        bus.addListener(EruditionRewards::login);
    }

    private static void advancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (IRON_TOOLS.equals(event.getAdvancement().id()) && event.getEntity() instanceof ServerPlayer player) {
            PathRewards.unlock(player, SrpsPaths.ERUDITION);
        }
    }

    private static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var advancement = player.server.getAdvancements().get(IRON_TOOLS);
        if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) {
            PathRewards.unlock(player, SrpsPaths.ERUDITION);
        }
    }
}
