package net.luoshu.srps.neoforge.system.path.general.gameplay;

import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// 核对玩家手动点燃TNT或苦力怕是否成功。
public final class IgnitionChecks {
    private IgnitionChecks() {}

    public static void block(PlayerInteractEvent.RightClickBlock event, Consumer<ServerPlayer> reward) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !tool(event.getItemStack())
            || !event.getLevel().getBlockState(event.getPos()).is(Blocks.TNT)) return;
        var pos = event.getPos().immutable();
        PathTasks.later(() -> {
            if (!event.isCanceled() && !event.getLevel().getBlockState(pos).is(Blocks.TNT)
                && !event.getLevel().getEntitiesOfClass(PrimedTnt.class, new AABB(pos).inflate(1),
                    tnt -> tnt.getOwner() == player).isEmpty()) reward.accept(player);
        });
    }

    public static void entity(PlayerInteractEvent.EntityInteract event, Consumer<ServerPlayer> reward) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !tool(event.getItemStack())
            || !(event.getTarget() instanceof Creeper creeper) || creeper.isIgnited()) return;
        PathTasks.later(() -> {
            if (!event.isCanceled() && creeper.isIgnited()) reward.accept(player);
        });
    }

    private static boolean tool(net.minecraft.world.item.ItemStack stack) {
        return stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE);
    }
}
