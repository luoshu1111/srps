package net.luoshu.srps.neoforge.system.path.nihility;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.system.path.general.data.PathState;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import net.minecraft.server.level.ServerPlayer;

public final class NihilityConversion {
    private NihilityConversion() {}
    public static double output(double input) {
        if (!Double.isFinite(input) || input <= 0 || input > PathProgress.MAX_PATH_EXP)
            throw Texts.error("srps.nihility_conversion.text_5");
        if (input % 100 != 0) throw Texts.error("srps.nihility_conversion.text_4");
        return input * 0.5;
    }
    public static float healthCost(double output) { return (float) (output / 10.0 * 2); }
    public static void convert(ServerPlayer player, PathType source, double input) {
        SrpsPaths.NIHILITY.requireEnabled();
        if (source == SrpsPaths.NIHILITY) throw Texts.error("srps.nihility_conversion.text_3");
        PathState state = PathData.get(player);
        if (!state.selection().unlocked().contains(SrpsPaths.NIHILITY)) throw Texts.error("srps.nihility_conversion.text_2");
        double gain = output(input);
        if (gain < 1) throw Texts.error("srps.nihility_conversion.text_1");
        var reduced = state.progress(source).add(-input);
        var increased = state.progress(SrpsPaths.NIHILITY).add(gain);
        PathData.set(player, state.withProgress(source, reduced).withProgress(SrpsPaths.NIHILITY, increased));
        float remaining = player.getHealth() - healthCost(gain);
        player.setHealth(Math.max(0, remaining));
        if (remaining <= 0) player.die(player.damageSources().magic());
    }
}
