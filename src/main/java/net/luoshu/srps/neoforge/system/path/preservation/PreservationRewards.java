package net.luoshu.srps.neoforge.system.path.preservation;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ArmorItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

// 存护命途独立处理放置、护甲、格挡和袭击胜利。
public final class PreservationRewards {
    private PreservationRewards() {}
    public static void register(IEventBus bus) {
        bus.addListener(EventPriority.LOWEST, PreservationRewards::place);
        bus.addListener(PreservationRewards::craft);
        bus.addListener(EventPriority.LOWEST, PreservationRewards::shield);
    }
    private static void place(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PathTasks.later(() -> { if (!event.isCanceled()) PathRewards.grant(player, SrpsPaths.PRESERVATION, 1); });
    }
    private static void craft(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getCrafting().getItem() instanceof ArmorItem armor)) return;
        PathRewards.unlock(player, SrpsPaths.PRESERVATION);
        if (PathRewards.first(player, "preservation/armor", BuiltInRegistries.ITEM.getKey(armor).toString()))
            PathRewards.grant(player, SrpsPaths.PRESERVATION, armor.getDefense());
    }
    private static void shield(LivingShieldBlockEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PathTasks.later(() -> {
            if (!event.isCanceled() && event.getBlocked() && event.getBlockedDamage() > 0) {
                PathRewards.grant(player, SrpsPaths.PRESERVATION, 2);
                PathRewards.unlock(player, SrpsPaths.PRESERVATION);
            }
        });
    }
    public static void raidWon(ServerPlayer player, String id) {
        if (PathRewards.first(player, "preservation/raids", id)) PathRewards.grant(player, SrpsPaths.PRESERVATION, 200);
    }
}
