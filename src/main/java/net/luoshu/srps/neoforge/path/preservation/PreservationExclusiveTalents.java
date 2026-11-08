package net.luoshu.srps.neoforge.path.preservation;

import net.luoshu.srps.neoforge.path.general.talent.AffixType;
import net.luoshu.srps.neoforge.path.general.talent.ExclusiveTalents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbilities;

// 独立防御实际抵消伤害时，按实际恢复的耐久结算瞬间修复和能耗。
public final class PreservationExclusiveTalents {
    private PreservationExclusiveTalents() {}
    public static void defenseBlocked(ServerPlayer player,float blocked) {
        if(!(blocked>0) || !Float.isFinite(blocked) || ExclusiveTalents.isSecondary())return;
        int armor=ExclusiveTalents.level(player,AffixType.ARMOR_BURST);
        int shield=ExclusiveTalents.level(player,AffixType.SHIELD_BURST);
        if(armor>0)for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}) {
            var stack=player.getItemBySlot(slot);
            if(stack.getItem() instanceof ArmorItem)repair(player,stack,armor);
        }
        if(shield>0)for(var slot:new EquipmentSlot[]{EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND}) {
            var stack=player.getItemBySlot(slot);
            if(stack.canPerformAction(ItemAbilities.SHIELD_BLOCK))repair(player,stack,shield);
        }
    }
    public static void repair(ServerPlayer player,ItemStack stack,int level) {
        if(level<=0 || stack.isEmpty() || !stack.isDamageableItem() || !stack.isDamaged())return;
        int amount=Math.min(stack.getDamageValue(),(int)Math.floor(stack.getMaxDamage()*level/10.0+1e-9));
        if(amount>0 && ExclusiveTalents.spend(player,amount/100.0))stack.setDamageValue(stack.getDamageValue()-amount);
    }
}
