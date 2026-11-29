package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.mojang.blaze3d.platform.NativeImage;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.common.PathSelector;
import net.luoshu.srps.neoforge.ui.theme.PathThemeColors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.function.Supplier;

final class ThemeIconControls extends UIElement {
    private static final List<String> INKS = List.of("icon_outline","icon_shadow","icon_midtone","icon_highlight","icon_accent");
    private static final List<String> SAMPLES = List.of("ability_nodes/constant","ability_nodes/amber_growth","ability_rules/health_change","ability_nodes/range");
    private final ThemeEditorData data;
    private final Supplier<PathThemeColors.Palette> palette;
    private final ThemeColorControl color;
    private final UIElement art = new UIElement().addClass("theme-icon-samples");
    private final Label note = new Label();
    private final int[][] pixels = new int[SAMPLES.size()][256];
    private final boolean[] custom = new boolean[SAMPLES.size()];
    private final Button reset = new Button();
    private DynamicTexture texture;
    private ResourceLocation preview;
    private String role = "batch";

    ThemeIconControls(ThemeEditorData data, Supplier<PathThemeColors.Palette> palette, Runnable exceptions) {
        this.data = data;
        this.palette = palette;
        addClass("theme-editor-body");
        var choices = new ArrayList<>(List.of("batch"));
        choices.addAll(INKS);
        choices.addAll(List.of("icon_tint","icon_hover_tint","icon_selected_tint","icon_disabled_tint"));
        var selector = new PathSelector<String>();
        selector.setId("theme-icon-role");
        selector.setCandidateUIProvider(key -> new Label().setText(key == null ? Component.empty() : key.equals("batch")
            ? Texts.component("srps.theme_editor.batch_color") : ThemeEditorRoles.label(key)).addClass("path-selector-option"));
        selector.setCandidates(choices);
        selector.setSelected(role, false);
        selector.setOnValueChanged(key -> { role = key; refresh(); });
        var single = new Button().setText(Texts.component("srps.theme_editor.exceptions"));
        single.setId("theme-icon-exceptions");
        single.setOnClick(e -> { if (e.button == 0 && valid()) exceptions.run(); });
        var left = new UIElement().addClass("theme-editor-fields");
        left.addChildren(new Label().setText(Texts.component("srps.theme_editor.bulk_icons")), art, selector, single);
        color = new ThemeColorControl("theme-icon", rgb -> {
            if (role.equals("batch")) {
                var shades = new PathThemeColors(Optional.of(new PathThemeColors.Palette(rgb)), Map.of()).resolved();
                INKS.forEach(key -> data.colors.put(key, key.equals("icon_midtone") ? rgb : shades.get(key)));
            } else data.colors.put(role, rgb);
            refresh();
        });
        reset.setText(Texts.component("srps.theme_editor.reset"));
        reset.setId("theme-icon-reset");
        reset.setOnClick(e -> {
            if (e.button != 0) return;
            if (role.equals("batch")) INKS.forEach(data.colors::remove);
            else data.colors.remove(role);
            refresh();
        });
        addChildren(left, new UIElement().addClass("theme-editor-palette").addChildren(color, note, reset));
    }

    boolean valid() { return color.valid(); }

    void open() {
        close();
        var mc = Minecraft.getInstance();
        for (int i = 0; i < SAMPLES.size(); i++) {
            var id = ResourceLocation.parse("srps:textures/ui/" + SAMPLES.get(i) + ".png");
            var replacement = data.icons.get(id);
            custom[i] = replacement != null;
            if (custom[i]) id = replacement.id();
            var file = custom[i] && replacement.file() != null ? replacement.file() : data.files.get(id);
            try (var stream = file == null ? mc.getResourceManager().open(id) : Files.newInputStream(file);
                 var source = NativeImage.read(stream)) {
                for (int p = 0; p < 256; p++) {
                    int w = custom[i] ? source.getWidth() : Math.min(16, source.getWidth());
                    int h = custom[i] ? source.getHeight() : Math.min(16, source.getHeight());
                    pixels[i][p] = source.getPixelRGBA((p % 16) * w / 16, (p / 16) * h / 16);
                }
            } catch (IOException invalid) { Arrays.fill(pixels[i], 0); }
        }
        texture = new DynamicTexture(76, 16, true);
        preview = mc.getTextureManager().register("srps_icon_preview", texture);
        art.getStyle().backgroundTexture(SpriteTexture.of(preview));
        refresh();
    }

    void close() {
        if (preview != null) Minecraft.getInstance().getTextureManager().release(preview);
        preview = null;
        texture = null;
    }

    private void refresh() {
        var resolved = data.scheme(palette.get()).resolved();
        var state = role.endsWith("_tint") ? role : "icon_tint";
        var mapping = PathUiIconTextures.replacements(resolved);
        var key = role.equals("batch") ? "icon_midtone" : role;
        color.showColor(data.colors.getOrDefault(key, resolved.getOrDefault(key,
            PathUiIconTextures.SOURCE_COLORS.getOrDefault(key, PathVisuals.iconTint(resolved, state, !mapping.isEmpty()) & 0xFFFFFF))));
        note.setDisplay(key.equals("icon_accent") && data.usePalette && palette.get().highlight().isPresent());
        note.setText(Texts.component("srps.theme_editor.unified_highlight"));
        reset.setActive(role.equals("batch") ? INKS.stream().anyMatch(data.colors::containsKey) : data.colors.containsKey(role));
        if (texture == null) return;
        for (int i = 0; i < pixels.length; i++) {
            int tint = PathVisuals.iconTint(resolved, state, custom[i] || !mapping.isEmpty());
            int abgrTint = 0xFF000000 | Integer.reverseBytes(tint & 0xFFFFFF) >>> 8;
            for (int p = 0; p < 256; p++) {
                int ink = custom[i] ? pixels[i][p] : PathUiIconTextures.recolor(pixels[i][p], mapping);
                texture.getPixels().setPixelRGBA(i * 20 + p % 16, p / 16, FastColor.ARGB32.multiply(ink, abgrTint));
            }
        }
        texture.upload();
    }
}
