package net.luoshu.srps.neoforge.system.path.general.gameplay;

import net.luoshu.srps.neoforge.registry.SrpsAttributes;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

// 攻击倍率在护甲计算前应用，独立防御在护甲计算后减伤。
public final class PathCombat {
    private PathCombat() {}
    public static double attackMultiplier(double attack) { return 1 + (Math.clamp(attack, 1, 5000) - 1) * 4 / 4999; }
    public static double damageReduction(double defense) { return Math.clamp(defense, 0, 9000) / 10000; }
    public static void attack(LivingIncomingDamageEvent event) {
        if(net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityEffects.isSecondary())return;
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker.getAttribute(SrpsAttributes.ATTACK) != null) {
            double multiplier=attackMultiplier(attacker.getAttributeValue(SrpsAttributes.ATTACK));
            event.setAmount((float)(event.getAmount()*multiplier));
        }
    }
    public static void defend(LivingDamageEvent.Pre event) {
        var entity = event.getEntity();
        if (entity.getAttribute(SrpsAttributes.DEFENSE) != null) {
            float before=event.getNewDamage();
            event.setNewDamage((float) (before * (1 - damageReduction(entity.getAttributeValue(SrpsAttributes.DEFENSE)))));
        }
    }
}
