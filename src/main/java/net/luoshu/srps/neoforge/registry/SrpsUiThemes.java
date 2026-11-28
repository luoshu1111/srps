package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.core.Registry;
import net.minecraft.resources.*;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;

public final class SrpsUiThemes {
    public static final ResourceKey<Registry<PathUiTheme>> KEY=ResourceKey.createRegistryKey(ResourceLocation.parse("srps:ui_theme"));
    public static final ResourceLocation DEFAULT=ResourceLocation.parse("srps:astral");
    private SrpsUiThemes() {}
    public static void register(DataPackRegistryEvent.NewRegistry event) {
        event.dataPackRegistry(KEY,PathUiTheme.PACK_CODEC,PathUiTheme.CODEC);
    }
}
