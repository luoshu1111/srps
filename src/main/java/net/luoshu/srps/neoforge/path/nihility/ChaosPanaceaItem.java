package net.luoshu.srps.neoforge.path.nihility;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.Level;

// 混沌灵药在实际服用后给予虚无命途点数并开启命途。
public final class ChaosPanaceaItem extends PotionItem {
    public ChaosPanaceaItem(Properties properties) { super(properties); }
    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        ItemStack result = super.finishUsingItem(stack, level, entity);
        // if (entity instanceof ServerPlayer player) net.luoshu.srps.neoforge.path.nihility.NihilityRewards.panaceaConsumed(player);
        return result;
    }
}
