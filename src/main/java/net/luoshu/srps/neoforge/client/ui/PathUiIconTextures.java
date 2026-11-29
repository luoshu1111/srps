package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

final class PathUiIconTextures {
    private static final Map<PathUiTheme, PathUiIconTextures> THEMES = new IdentityHashMap<>();
    static final Map<String,Integer> SOURCE_COLORS = Map.of(
        "icon_outline", 0x101923, "icon_shadow", 0x536B7D, "icon_midtone", 0x9DB4C5,
        "icon_highlight", 0xE4EFF5, "icon_accent", 0xD5B77B);
    private final Map<Integer,Integer> replacements;
    private final Map<ResourceLocation,ResourceLocation> generated = new HashMap<>();
    private final Map<Icon,SpriteTexture> sprites = new HashMap<>();
    private final int index;
    private final PathUiTheme theme;
    final IGuiTexture selectionFrame;
    final boolean styledSelectionFrame;

    record Icon(ResourceLocation source, int column) {}

    private PathUiIconTextures(PathUiTheme theme) {
        this.theme = theme;
        replacements = replacements(theme);
        index = THEMES.size();
        var frame = theme.images().get("selection_frame");
        styledSelectionFrame = frame != null || theme.colors().containsKey("selection_frame");
        int alpha = Math.round(255 * theme.opacity().getOrDefault("selection_frame", 1f)) << 24;
        selectionFrame = frame == null
            ? new ColorBorderTexture(1, (theme.color("selection_frame", 0xFFD5B77B) & 0xFFFFFF) | alpha)
            : SpriteTexture.of(frame).setColor(alpha | 0xFFFFFF);
    }

    static Map<Integer,Integer> replacements(PathUiTheme theme) {
        return replacements(theme.colors());
    }

    static Map<Integer,Integer> replacements(Map<String,Integer> colors) {
        var result = new HashMap<Integer,Integer>();
        SOURCE_COLORS.forEach((role, rgb) -> {
            var replacement = colors.get(role);
            if (replacement != null && !replacement.equals(rgb))
                result.put(Integer.reverseBytes(rgb) >>> 8, Integer.reverseBytes(replacement) >>> 8);
        });
        return Map.copyOf(result);
    }

    static int recolor(int abgr, Map<Integer,Integer> replacements) {
        if ((abgr >>> 24) == 0) return abgr;
        return (abgr & 0xFF000000) | replacements.getOrDefault(abgr & 0xFFFFFF, abgr & 0xFFFFFF);
    }

    static PathUiIconTextures of(PathUiTheme theme) {
        return THEMES.computeIfAbsent(theme, PathUiIconTextures::new);
    }

    static boolean customInks(PathUiTheme theme) {
        return SOURCE_COLORS.keySet().stream().anyMatch(theme.colors()::containsKey);
    }

    boolean usesCustomArt(Icon icon) {
        return !replacements.isEmpty() || theme.icons().containsKey(icon.source());
    }

    SpriteTexture sprite(Icon icon) {
        var sprite = sprites.get(icon);
        if (sprite == null) {
            var replacement = theme.icons().get(icon.source());
            if (replacement != null) {
                sprite = SpriteTexture.of(replacement);
            } else {
                var location = replacements.isEmpty() ? icon.source() : generated.computeIfAbsent(icon.source(), this::generate);
                sprite = SpriteTexture.of(location).setSprite(icon.column() * 16, 0, 16, 16);
            }
            sprites.put(icon, sprite);
        }
        return sprite;
    }

    private ResourceLocation generate(ResourceLocation source) {
        var id = source.withPrefix("dynamic/srps_ui_icons/" + index + "/");
        Minecraft.getInstance().getTextureManager().register(id, new SimpleTexture(source) {
            @Override protected TextureImage getTextureImage(ResourceManager resources) {
                try (var stream = resources.open(source)) {
                    var pixels = NativeImage.read(stream);
                    pixels.applyToAllPixels(pixel -> recolor(pixel, replacements));
                    return new TextureImage(null, pixels);
                } catch (IOException error) {
                    return new TextureImage(error);
                }
            }
        });
        return id;
    }

    static void clear() {
        var manager = Minecraft.getInstance().getTextureManager();
        THEMES.values().forEach(cache -> cache.generated.values().forEach(manager::release));
        THEMES.clear();
    }
}
