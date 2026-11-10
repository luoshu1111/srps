package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;

// 扣除效果能量并隔离次生效果，避免递归触发。
public final class PathAbilityEffects {
    private static final ThreadLocal<Boolean> SECONDARY=ThreadLocal.withInitial(() -> false);
    private PathAbilityEffects() {}
    public static boolean spend(ServerPlayer player,double amount) {
        if(!Double.isFinite(amount) || amount<0)return false;
        // double points=PathData.getImaginaryEnergy(player);
        // if(points<amount)return false;
        // PathData.setImaginaryEnergy(player,points-amount);
        return true;
    }
    public static void secondary(Runnable action) {
        boolean previous=SECONDARY.get();SECONDARY.set(true);
        try {action.run();} finally {if(previous)SECONDARY.set(true);else SECONDARY.remove();}
    }
    public static boolean isSecondary() {return SECONDARY.get();}
}
