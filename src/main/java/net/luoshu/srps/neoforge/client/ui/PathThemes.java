package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import java.util.Objects;
import net.luoshu.srps.neoforge.system.path.general.*;
import net.neoforged.api.distmarker.*;

@OnlyIn(Dist.CLIENT)
public final class PathThemes {
    private PathThemes() {}
    public static PathDefinition.Palette forPath(PathType path) {
        return Objects.requireNonNull(path).definition().palette().orElseThrow(() -> Texts.error("srps.path_themes.text_1", path.getSerializedName()));
    }
}
