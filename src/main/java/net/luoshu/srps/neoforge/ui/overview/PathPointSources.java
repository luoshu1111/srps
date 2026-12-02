package net.luoshu.srps.neoforge.ui.overview;

import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.PathType;

public final class PathPointSources {
    private PathPointSources() {}

    public static List<Component> entries(PathType path) {
        return path.definition().pointSources();
    }

    public static String note(PathType path) {
        return Texts.format("srps.path_point_sources.text_2", (path == SrpsPaths.NIHILITY ? "srps.path_point_sources.text_1" : ""));
    }
}
