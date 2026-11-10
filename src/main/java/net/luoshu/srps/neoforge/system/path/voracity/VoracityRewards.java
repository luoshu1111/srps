package net.luoshu.srps.neoforge.system.path.voracity;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.registry.SrpsPathData;

import net.luoshu.srps.neoforge.system.path.general.data.PathHistory;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 贪饕命途独立记录食物、物品、方块和生物类型的新发现。
public final class VoracityRewards {
    private VoracityRewards() {}
    public static void register(IEventBus bus) {
        bus.addListener(VoracityRewards::start);
        bus.addListener(VoracityRewards::finish);
        bus.addListener(VoracityRewards::cake);
    }
    private static void start(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer player)
            player.getPersistentData().putInt("srps_food_before", player.getFoodData().getFoodLevel());
    }
    private static void finish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var food = event.getItem().getFoodProperties(player);
        if (food == null) return;
        consumedItem(player, event.getItem());
        if (food.canAlwaysEat() && player.getPersistentData().getInt("srps_food_before") >= 20)
            PathRewards.unlock(player, SrpsPaths.VORACITY);
    }
    public static void consumedItem(ServerPlayer player, ItemStack stack) {
        PathRewards.grant(player, SrpsPaths.VORACITY, 1);
        if (PathRewards.first(player, "voracity/items", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()))
            PathRewards.grant(player, SrpsPaths.VORACITY, 5);
        if (player.getRandom().nextFloat() < 0.05F) PathRewards.unlock(player, SrpsPaths.VORACITY);
    }
    private static void cake(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        long count = player.getStats().getValue(Stats.CUSTOM.get(Stats.EAT_CAKE_SLICE));
        PathHistory history = player.getData(SrpsPathData.HISTORY);
        long previous = history.counter("voracity/cake_stat");
        if (count == previous) return;
        player.setData(SrpsPathData.HISTORY, history.withCounter("voracity/cake_stat", count));
        if (previous < 0 || count <= previous) return;
        for (long i = previous; i < count; i++) {
            PathRewards.grant(player, SrpsPaths.VORACITY, 1);
            if (PathRewards.first(player, "voracity/blocks", "minecraft:cake")) PathRewards.grant(player, SrpsPaths.VORACITY, 5);
            if (player.getRandom().nextFloat() < 0.05F) PathRewards.unlock(player, SrpsPaths.VORACITY);
        }
    }
}
