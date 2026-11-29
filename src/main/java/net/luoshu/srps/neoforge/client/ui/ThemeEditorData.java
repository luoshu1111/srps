package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.ui.theme.PathThemeColors;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.resources.ResourceLocation;

import java.nio.file.Path;
import java.util.*;

final class ThemeEditorData {
    record Asset(ResourceLocation id, Path file) {
        static Asset imported(Path path, boolean stylesheet) {
            String folder = stylesheet ? "lss/themes/" : "textures/gui/";
            String extension = stylesheet ? ".lss" : ".png";
            return new Asset(ResourceLocation.fromNamespaceAndPath("srps_custom", folder + UUID.randomUUID() + extension), path);
        }
    }

    record Translation(String title, String description) {
        static final Translation EMPTY = new Translation("", "");
    }

    final Map<String, Translation> translations = new TreeMap<>();
    String nameKey = "";
    ResourceLocation editingId;
    final Map<String, Integer> colors = new TreeMap<>();
    final Map<String, Float> opacity = new TreeMap<>();
    final Set<String> inverted = new TreeSet<>();
    final Map<String, Asset> images = new TreeMap<>();
    final Map<ResourceLocation, Asset> icons = new TreeMap<>();
    final Map<ResourceLocation, Path> files = new TreeMap<>();
    boolean usePalette = true, solid, animated = true, blur;
    ResourceLocation renderer = PathUiTheme.PLAIN;
    Asset stylesheet, background;
    String stylesheetText;
    final ResourceLocation authoredSheet = ResourceLocation.fromNamespaceAndPath("srps_custom", "lss/themes/" + UUID.randomUUID() + ".lss");
    Path cover;
    String description = "";

    void load(ResourceLocation id, PathUiTheme theme) {
        editingId = id;
        nameKey = theme.name();
        colors.putAll(theme.colorScheme().overrides());
        usePalette = theme.colorScheme().palette().isPresent();
        solid = theme.solidBackground();
        animated = theme.animated();
        blur = theme.blurTooltipBackground();
        renderer = theme.renderer();
        stylesheet = new Asset(theme.stylesheet(), null);
        background = theme.backgroundImage().map(image -> new Asset(image, null)).orElse(null);
        inverted.addAll(theme.invertedPatterns());
        opacity.putAll(theme.opacity());
        theme.images().forEach((role, image) -> images.put(role, new Asset(image, null)));
        theme.icons().forEach((icon, image) -> icons.put(icon, new Asset(image, null)));
    }

    PathThemeColors scheme(PathThemeColors.Palette palette) {
        return new PathThemeColors(usePalette ? Optional.of(palette) : Optional.empty(), colors);
    }

    CustomThemePack.Draft snapshot(String name, PathThemeColors.Palette palette) {
        var attachments = new HashMap<>(files);
        var imageIds = new TreeMap<String, ResourceLocation>();
        var iconIds = new TreeMap<ResourceLocation, ResourceLocation>();
        images.forEach((role, asset) -> imageIds.put(role, collect(asset, attachments)));
        icons.forEach((key, asset) -> iconIds.put(key, collect(asset, attachments)));
        var sheet = stylesheetText != null ? authoredSheet : stylesheet == null ? PathUiTheme.BASE_STYLESHEET : collect(stylesheet, attachments);
        var bg = Optional.ofNullable(background).map(asset -> collect(asset, attachments));
        return new CustomThemePack.Draft(name, scheme(palette), palette.accent(), List.copyOf(inverted), solid, animated, blur,
            sheet, renderer, bg, Map.copyOf(imageIds), Map.copyOf(iconIds), Map.copyOf(opacity), Map.copyOf(attachments), cover, description, stylesheetText, nameKey, Map.copyOf(translations));
    }

    private static ResourceLocation collect(Asset asset, Map<ResourceLocation, Path> attachments) {
        if (asset.file != null) {
            var previous = attachments.putIfAbsent(asset.id, asset.file);
            if (previous != null && !previous.equals(asset.file)) throw new IllegalArgumentException(asset.id.toString());
        }
        return asset.id;
    }

    static boolean safeAssetId(ResourceLocation id) {
        return id != null && !id.getNamespace().equals(".") && !id.getNamespace().equals("..")
            && Arrays.stream(id.getPath().split("/", -1)).noneMatch(p -> p.isEmpty() || p.equals(".") || p.equals(".."));
    }
}
