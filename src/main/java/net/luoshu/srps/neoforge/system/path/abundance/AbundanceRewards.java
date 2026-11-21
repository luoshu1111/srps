package net.luoshu.srps.neoforge.system.path.abundance;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.gameplay.*;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.living.*;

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
        double amount = stack.is(Items.ENCHANTED_GOLDEN_APPLE) ? 100 : stack.is(Items.GOLDEN_APPLE) ? 50 : stack.is(Items.GOLDEN_CARROT) ? 10 : 0;
        if (amount > 0) {
            PathRewards.grant(player, SrpsPaths.ABUNDANCE, amount);
            PathRewards.unlock(player, SrpsPaths.ABUNDANCE);
        }
    }
    private static void totem(LivingUseTotemEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getTotem().is(Items.TOTEM_OF_UNDYING)) return;
        PathTasks.later(() -> { if (!event.isCanceled()) PathRewards.grant(player, SrpsPaths.ABUNDANCE, 200); });
    }
    private static void heal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        float before=player.getHealth(),maximum=player.getMaxHealth();
        double erosion=player.tickCount==0?0:AbundanceErosion.activePoints(player);
        PathTasks.later(() -> {
            if(!event.isCanceled() && before>0) {
                float after=AbundanceErosion.healthAfter(before,Math.min(maximum,before+event.getAmount()),maximum,erosion);
                PathRewards.grant(player,SrpsPaths.ABUNDANCE,Math.max(0,after-before));
            }
        });
    }
}
