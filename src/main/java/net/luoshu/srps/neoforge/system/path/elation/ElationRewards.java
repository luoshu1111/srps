package net.luoshu.srps.neoforge.system.path.elation;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.registry.SrpsPathData;

import net.luoshu.srps.neoforge.system.path.general.gameplay.IgnitionChecks;
import net.luoshu.srps.neoforge.system.path.general.data.PathHistory;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.data.PathState;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks;
import net.luoshu.srps.neoforge.system.path.general.progression.PathUnlocks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 欢愉命途独立处理新食物、蛋糕、烟花、点燃和雷击。
public final class ElationRewards {
    private ElationRewards() {}
    public static void register(IEventBus bus) {
        bus.addListener(ElationRewards::food);
        bus.addListener(ElationRewards::cake);
        bus.addListener(EventPriority.LOWEST, ElationRewards::firework);
        bus.addListener(ElationRewards::lightning);
        bus.addListener(EventPriority.LOWEST, ElationRewards::igniteBlock);
        bus.addListener(EventPriority.LOWEST, ElationRewards::igniteEntity);
    }
    public static PathState checkPoints(PathState state) {
        return state.progress(SrpsPaths.ELATION).pathExp() >= PathUnlocks.ELATION_EXP
            ? state.withSelection(state.selection().unlock(SrpsPaths.ELATION)) : state;
    }
    private static void food(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getItem().getFoodProperties(player) == null) return;
        if (PathRewards.first(player, "elation/items", BuiltInRegistries.ITEM.getKey(event.getItem().getItem()).toString()))
            PathRewards.grant(player, SrpsPaths.ELATION, 5);
    }
    private static void cake(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        long count = player.getStats().getValue(Stats.CUSTOM.get(Stats.EAT_CAKE_SLICE));
        PathHistory history = player.getData(SrpsPathData.HISTORY);
        long previous = history.counter("elation/cake_stat");
        if (count == previous) return;
        player.setData(SrpsPathData.HISTORY, history.withCounter("elation/cake_stat", count));
        if (previous < 0 || count <= previous) return;
        PathRewards.grant(player, SrpsPaths.ELATION, (count - previous) * 2);
        if (PathRewards.first(player, "elation/firsts", "cake")) {
            PathRewards.grant(player, SrpsPaths.ELATION, 100);
            PathRewards.unlock(player, SrpsPaths.ELATION);
        }
        if (PathRewards.first(player, "elation/blocks", "minecraft:cake")) PathRewards.grant(player, SrpsPaths.ELATION, 5);
    }
    private static void firework(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getEntity() instanceof FireworkRocketEntity rocket)
            || !(rocket.getOwner() instanceof ServerPlayer player)) return;
        PathTasks.later(() -> {
            if (!event.isCanceled()) {
                PathRewards.grant(player, SrpsPaths.ELATION, 2);
                PathRewards.unlock(player, SrpsPaths.ELATION);
            }
        });
    }
    private static void lightning(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0
            && event.getSource().is(DamageTypes.LIGHTNING_BOLT)) PathRewards.unlock(player, SrpsPaths.ELATION);
    }
    private static void igniteBlock(PlayerInteractEvent.RightClickBlock event) {
        IgnitionChecks.block(event, player -> PathRewards.grant(player, SrpsPaths.ELATION, 5));
    }
    private static void igniteEntity(PlayerInteractEvent.EntityInteract event) {
        IgnitionChecks.entity(event, player -> PathRewards.grant(player, SrpsPaths.ELATION, 5));
    }
}
