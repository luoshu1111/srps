package net.luoshu.srps.neoforge.system.path.abundance;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.*;

// 丰饶命途处理金制食物、图腾和有效治疗。
public final class AbundanceRewards {
    private AbundanceRewards() {}
    public static void register(IEventBus bus) {
        bus.addListener(AbundanceRewards::food);
        bus.addListener(EventPriority.LOWEST, AbundanceRewards::totem);
        bus.addListener(EventPriority.LOWEST, AbundanceRewards::heal);
    }
    private static void food(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var stack = event.getItem();
        double amount = stack.is(Items.ENCHANTED_GOLDEN_APPLE) ? 10 : stack.is(Items.GOLDEN_APPLE) ? 5 : stack.is(Items.GOLDEN_CARROT) ? 1 : 0;
        if (amount > 0) {
            PathRewards.grant(player, SrpsPaths.ABUNDANCE, amount);
            PathRewards.unlock(player, SrpsPaths.ABUNDANCE);
        }
    }
    private static void totem(LivingUseTotemEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getTotem().is(Items.TOTEM_OF_UNDYING)) return;
        PathTasks.later(() -> { if (!event.isCanceled()) PathRewards.grant(player, SrpsPaths.ABUNDANCE, 20); });
    }
    private static void heal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        float before=player.getHealth(),maximum=player.getMaxHealth();
        double erosion=player.tickCount==0?0:AbundanceErosion.snapshot(player).points();
        PathTasks.later(() -> {
            if(!event.isCanceled() && before>0) {
                float after=AbundanceErosion.healthAfter(before,Math.min(maximum,before+event.getAmount()),maximum,erosion);
                PathRewards.grant(player,SrpsPaths.ABUNDANCE,Math.max(0,after-before)*.05);
            }
        });
    }
}
