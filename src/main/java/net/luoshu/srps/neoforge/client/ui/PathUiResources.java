package net.luoshu.srps.neoforge.client.ui;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

public final class PathUiResources<T> extends SimpleJsonResourceReloadListener {
    public static final PathUiResources<PathUiTheme> THEMES = new PathUiResources<>("srps/ui_theme", PathUiTheme.PACK_CODEC);
    public static final PathUiResources<PathPackPage> PAGES = new PathUiResources<>("srps/ui_page", PathPackPage.CODEC);
    private final Codec<T> codec;
    private Map<ResourceLocation, T> entries = Map.of();

    private PathUiResources(String directory, Codec<T> codec) {
        super(new Gson(), directory);
        this.codec = codec;
    }

    public Map<ResourceLocation, T> entries() {
        return entries;
    }

    void watch(UIElement owner, Consumer<Map<ResourceLocation, T>> update) {
        var refresh = new Runnable() {
            private Map<ResourceLocation, T> previous;

            public void run() {
                if (previous != entries) {
                    previous = entries;
                    update.accept(entries);
                }
            }
        };
        refresh.run();
        owner.addEventListener(UIEvents.TICK, event -> refresh.run());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> definitions, ResourceManager resources, ProfilerFiller profiler) {
        var loaded = new TreeMap<ResourceLocation, T>();
        definitions.forEach((id, json) -> {
            codec.parse(JsonOps.INSTANCE, json).ifSuccess(value -> loaded.put(id, value))
                .ifError(error -> LogUtils.getLogger().warn(Texts.format("srps.ui_pack.invalid_definition", getPreparedPath(id), error.message())));
        });
        entries = Collections.unmodifiableMap(loaded);
    }
}
