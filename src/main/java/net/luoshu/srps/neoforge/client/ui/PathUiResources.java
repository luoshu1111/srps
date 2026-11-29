package net.luoshu.srps.neoforge.client.ui;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.io.IOException;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

public final class PathUiResources extends SimpleJsonResourceReloadListener {
    public static final PathUiResources THEMES = new PathUiResources();
    private Map<ResourceLocation, PathUiTheme> entries = Map.of();
    private final Map<String, Optional<ResourceLocation>> covers = new HashMap<>();

    private PathUiResources() {
        super(new Gson(), "srps/ui_theme");
    }

    public Map<ResourceLocation, PathUiTheme> entries() {
        return entries;
    }

    Optional<PackResources> source(ResourceLocation theme) {
        return Minecraft.getInstance().getResourceManager().getResource(getPreparedPath(theme)).map(resource -> resource.source());
    }

    boolean fromPack(CustomThemePack pack) {
        return source(pack.themeId()).map(resource -> resource.packId().equals(pack.packId())).orElse(false);
    }

    Optional<ResourceLocation> cover(ResourceLocation theme) {
        var resources = Minecraft.getInstance().getResourceManager();
        return resources.getResource(getPreparedPath(theme)).flatMap(resource ->
            covers.computeIfAbsent(resource.sourcePackId(), ignored -> loadCover(resource.source())));
    }

    Component displayName(ResourceLocation id, PathUiTheme theme) {
        if (CustomThemePack.generated(id, theme)) {
            if (Language.getInstance().has(theme.name() + ".literal_title"))
                return Texts.component(theme.name() + ".literal_title", Component.literal("%"));
            var pack = sourcePack(id);
            if (pack.isPresent()) return pack.get().getDescription().plainCopy();
        }
        return Texts.component(theme.name());
    }

    private Optional<Pack> sourcePack(ResourceLocation id) {
        var client = Minecraft.getInstance();
        return client.getResourceManager().getResource(getPreparedPath(id))
            .map(resource -> client.getResourcePackRepository().getPack(resource.sourcePackId()));
    }

    Component description(ResourceLocation id, PathUiTheme theme) {
        var literal = theme.name() + ".literal_description";
        if (CustomThemePack.generated(id, theme) && Language.getInstance().has(literal))
            return Texts.component(literal, Component.literal("%"));
        var key = theme.name() + ".description";
        if (Language.getInstance().has(key)) return Texts.component(key);
        if (CustomThemePack.generated(id, theme)) return Texts.component("srps.theme_editor.pack_description");
        return sourcePack(id).map(Pack::getDescription)
            .filter(description -> !description.getString().isBlank())
            .orElseGet(() -> Texts.component("srps.theme.no_description"));
    }

    private Optional<ResourceLocation> loadCover(PackResources pack) {
        var image = pack.getRootResource("pack.png");
        if (image == null) return Optional.empty();
        try (var stream = image.get()) {
            var texture = new DynamicTexture(NativeImage.read(stream));
            return Optional.of(Minecraft.getInstance().getTextureManager().register("srps_theme_cover", texture));
        } catch (IOException error) {
            LogUtils.getLogger().warn(Texts.format("srps.ui_pack.invalid_definition", pack.packId(), error.getMessage()));
            return Optional.empty();
        }
    }

    void watch(UIElement owner, Runnable update) {
        var refresh = new Runnable() {
            private Map<ResourceLocation, PathUiTheme> previous;

            public void run() {
                if (previous != entries) {
                    previous = entries;
                    update.run();
                }
            }
        };
        refresh.run();
        owner.addEventListener(UIEvents.TICK, event -> refresh.run());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> definitions, ResourceManager resources, ProfilerFiller profiler) {
        covers.values().forEach(icon -> icon.ifPresent(id -> Minecraft.getInstance().getTextureManager().release(id)));
        covers.clear();
        var loaded = new TreeMap<ResourceLocation, PathUiTheme>();
        definitions.forEach((id, json) -> {
            PathUiTheme.PACK_CODEC.parse(JsonOps.INSTANCE, json).ifSuccess(value -> loaded.put(id, value))
                .ifError(error -> LogUtils.getLogger().warn(Texts.format("srps.ui_pack.invalid_definition", getPreparedPath(id), error.message())));
        });
        entries = Collections.unmodifiableMap(loaded);
    }
}
