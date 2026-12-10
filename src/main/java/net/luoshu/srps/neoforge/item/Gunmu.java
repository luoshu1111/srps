package net.luoshu.srps.neoforge.item;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;

public final class Gunmu extends PathAccessory {
    private static final int AVOID_TARGET_PERCENT = 30;

    Gunmu() {
        super(SrpsPaths.ERUDITION, 20, false, 1);
    }

    @Override public Component effect(int strength) {
        return Texts.component(getDescriptionId() + ".effect", AVOID_TARGET_PERCENT);
    }

    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer player
            && event.getEntity() instanceof Mob mob && mob.getTarget() != player
            && GUNMU.get().equippedStrength(player) > 0 && mob.getRandom().nextInt(100) < AVOID_TARGET_PERCENT)
            event.setCanceled(true);
    }
}
