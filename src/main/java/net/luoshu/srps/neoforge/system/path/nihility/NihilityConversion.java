package net.luoshu.srps.neoforge.system.path.nihility;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.system.path.general.data.PathState;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import net.minecraft.server.level.ServerPlayer;

// 虚无吞没指定命途点数，折损一半并按输出命途点数扣除生命。
public final class NihilityConversion {
    private NihilityConversion() {}
    public static double output(double input) {
        if (!Double.isFinite(input) || input <= 0 || input > PathProgress.MAX_PATH_EXP)
            throw new IllegalArgumentException("请输入有效的正数命途点数");
        if (input % 100 != 0) throw new IllegalArgumentException("转化命途点数须为 100 的整数倍");
        return input * 0.5;
    }
    public static float healthCost(double output) { return (float) (output / 10.0 * 2); }
    public static void convert(ServerPlayer player, PathType source, double input) {
        SrpsPaths.NIHILITY.requireEnabled();
        if (source == SrpsPaths.NIHILITY) throw new IllegalArgumentException("不能吞没虚无自身");
        PathState state = PathData.get(player);
        if (!state.selection().unlocked().contains(SrpsPaths.NIHILITY)) throw new IllegalArgumentException("虚无命途尚未开启");
        double gain = output(input);
        if (gain < 1) throw new IllegalArgumentException("转化后的命途点数不足1点");
        var reduced = state.progress(source).add(-input);
        var increased = state.progress(SrpsPaths.NIHILITY).add(gain);
        PathData.set(player, state.withProgress(source, reduced).withProgress(SrpsPaths.NIHILITY, increased));
        float remaining = player.getHealth() - healthCost(gain);
        player.setHealth(Math.max(0, remaining));
        if (remaining <= 0) player.die(player.damageSources().magic());
    }
}
