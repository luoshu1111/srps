package net.luoshu.srps.neoforge.system.path.destruction;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.gameplay.IgnitionChecks;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks;
import net.luoshu.srps.neoforge.system.path.general.progression.PathUnlocks;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

// 毁灭命途的击杀、挖掘与手动点燃奖励。
public final class DestructionRewards {
    private DestructionRewards() {}
    public static void register(IEventBus bus) {
        bus.addListener(EventPriority.LOWEST, DestructionRewards::death);
        bus.addListener(EventPriority.LOWEST, DestructionRewards::breakBlock);
        bus.addListener(EventPriority.LOWEST, DestructionRewards::igniteBlock);
        bus.addListener(EventPriority.LOWEST, DestructionRewards::igniteEntity);
    }
    private static void death(LivingDeathEvent event) {
        ServerPlayer player = PathRewards.killer(event.getEntity(), event.getSource());
        if (player == null) return;
        double points = event.getEntity() instanceof Villager ? 3 : event.getEntity() instanceof Enemy ? 1 : 2;
        PathTasks.later(() -> {
            if (!event.isCanceled() && !event.getEntity().isAlive()) {
                PathRewards.grant(player, SrpsPaths.DESTRUCTION, points);
                unlock(player);
            }
        });
    }
    private static void breakBlock(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || player.isCreative()) return;
        var state = event.getState();
        var pos = event.getPos().immutable();
        PathTasks.later(() -> {
            if (!event.isCanceled() && !event.getLevel().getBlockState(pos).equals(state))
                PathRewards.grant(player, SrpsPaths.DESTRUCTION, 0.1);
        });
    }
    private static void igniteBlock(PlayerInteractEvent.RightClickBlock event) {
        IgnitionChecks.block(event, DestructionRewards::ignited);
    }
    private static void igniteEntity(PlayerInteractEvent.EntityInteract event) {
        IgnitionChecks.entity(event, DestructionRewards::ignited);
    }
    private static void ignited(ServerPlayer player) {
        PathRewards.grant(player, SrpsPaths.DESTRUCTION, 5);
        unlock(player);
    }
    private static void unlock(ServerPlayer player) {
        if (PathData.getPathExp(player, SrpsPaths.DESTRUCTION) >= PathUnlocks.DESTRUCTION_EXP)
            PathRewards.unlock(player, SrpsPaths.DESTRUCTION);
    }
}
