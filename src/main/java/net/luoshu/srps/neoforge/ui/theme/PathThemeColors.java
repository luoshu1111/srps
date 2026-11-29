package net.luoshu.srps.neoforge.ui.theme;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.DyeColor;

public final class PathThemeColors {
    public static DataResult<Integer> parseColor(String value) {
        if (value.matches("#?[0-9A-Fa-f]{6}"))
            return DataResult.success(Integer.parseInt(value.replace("#", ""), 16));
        var dye = DyeColor.byName(value, null);
        return dye == null ? DataResult.error(() -> Texts.format("srps.path_ui_theme.text_2", value)) :
            DataResult.success(dye.getTextureDiffuseColor() & 0xFFFFFF);
    }

    private static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(PathThemeColors::parseColor, color -> {
        for (var dye : DyeColor.values())
            if ((dye.getTextureDiffuseColor() & 0xFFFFFF) == color) return dye.getSerializedName();
        return String.format(Locale.ROOT, "%06X", color);
    });

    public record Palette(int accent, Optional<Integer> surface, Optional<Integer> frame, Optional<Integer> text, Optional<Integer> highlight) {
        private static final Codec<Palette> OBJECT = RecordCodecBuilder.create(i -> i.group(
            COLOR.fieldOf("accent").forGetter(Palette::accent),
            COLOR.optionalFieldOf("surface").forGetter(Palette::surface),
            COLOR.optionalFieldOf("frame").forGetter(Palette::frame),
            COLOR.optionalFieldOf("text").forGetter(Palette::text),
            COLOR.optionalFieldOf("highlight").forGetter(Palette::highlight)
        ).apply(i, Palette::new));
        private static final Codec<Palette> CODEC = Codec.either(COLOR, OBJECT).xmap(
            either -> either.map(Palette::new, value -> value),
            p -> p.surface.isEmpty() && p.frame.isEmpty() && p.text.isEmpty() && p.highlight.isEmpty() ? Either.left(p.accent) : Either.right(p));

        public Palette(int accent) {
            this(accent, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
        }

        public Palette {
            checkRgb(accent);
            surface.ifPresent(PathThemeColors::checkRgb);
            frame.ifPresent(PathThemeColors::checkRgb);
            text.ifPresent(PathThemeColors::checkRgb);
            highlight.ifPresent(PathThemeColors::checkRgb);
        }

        private Map<String,Integer> generate() {
            int panel = surface.orElseGet(() -> mix(0x1B1520, accent, .18f));
            int contrast = inkOn(panel);
            int edge = contrastRatio(panel, accent) < 3 ? mix(accent, contrast, .5f) : accent;
            int ink = text.orElseGet(() -> mix(contrast, edge, .09f));
            int selected = highlight.orElseGet(() -> mix(0xFFDEAB, edge, .13f));
            int inset = mix(panel, 0x100C15, .44f);
            int deep = mix(panel, 0x100C15, .57f);
            int button = mix(panel, edge, .22f);
            int hover = mix(panel, edge, .38f);
            int primary = mix(edge, 0xFFFFFF, .35f);
            int muted = mix(ink, panel, .22f);
            int line = mix(panel, edge, .72f);
            var roles = new HashMap<String,Integer>();
            put(roles, panel, "panel", "popup_background", "tooltip_header");
            put(roles, inset, "page_background", "node_icon_background", "input_background", "socket_background", "scroll_track");
            put(roles, deep, "canvas", "icon_outline");
            put(roles, mix(panel, edge, .06f), "node_background", "tooltip_section");
            put(roles, mix(panel, inset, .45f), "tooltip_background", "node_icon_disabled");
            put(roles, button, "button_background", "node_icon_pressed", "slider_track");
            put(roles, hover, "button_hover", "node_icon_hover", "node_icon_selected");
            put(roles, mix(panel, edge, .10f), "button_pressed", "button_disabled");
            put(roles, edge, "frame", "button_frame", "node_frame", "slider_fill", "port", "icon_midtone", "level_available", "grid_accent", "emblem");
            put(roles, line, "panel_frame", "node_icon_frame", "socket_frame", "input_frame", "popup_frame", "port_frame", "divider", "scroll_thumb", "tooltip_divider", "icon_shadow", "level_rim", "grid_line", "slider_tick");
            put(roles, mix(panel, muted, .43f), "level_locked", "node_icon_disabled_frame");
            put(roles, primary, "primary_background", "page_frame", "tooltip_frame", "port_pressed", "scroll_hover", "slider_handle", "wire_normal", "expand_normal");
            put(roles, mix(primary, 0xFFFFFF, .35f), "primary_hover", "port_hover", "slider_hover", "expand_hover", "level_hover");
            put(roles, mix(primary, edge, .5f), "primary_pressed", "slider_pressed", "scroll_pressed");
            put(roles, inkOn(primary), "primary_text");
            put(roles, ink, "text", "title_text", "button_text", "input_text", "node_title", "tooltip_title", "tooltip_text", "level_owned", "milestone_text", "path_logo", "action_icon", "toolbar_icon", "budget_text");
            put(roles, muted, "muted_text", "tooltip_hint", "node_text", "level_text", "button_disabled_text", "action_icon_disabled", "expand_disabled");
            putHighlight(roles, selected);
            put(roles, mix(edge, 0xFFFFFF, .78f), "icon_highlight", "action_icon_hover");
            put(roles, mix(0xA5A5A5, edge, .18f), "icon_disabled_tint");
            return roles;
        }
    }

    static final MapCodec<PathThemeColors> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Palette.CODEC.optionalFieldOf("palette").forGetter(c -> c.palette),
        Codec.unboundedMap(Codec.STRING, COLOR).optionalFieldOf("colors", Map.of()).forGetter(c -> c.overrides)
    ).apply(i, PathThemeColors::new));

    private final Optional<Palette> palette;
    private final Map<String,Integer> overrides;
    private final Map<String,Integer> resolved;

    public PathThemeColors(Optional<Palette> palette, Map<String,Integer> overrides) {
        this.palette = palette;
        this.overrides = Map.copyOf(overrides);
        this.overrides.values().forEach(PathThemeColors::checkRgb);
        this.resolved = palette.map(p -> {
            var colors = p.generate();
            var frame = this.overrides.getOrDefault("frame", p.frame().orElse(null));
            if (frame != null)
                put(colors, frame, "frame", "page_frame", "panel_frame", "button_frame", "node_frame", "node_icon_frame",
                    "input_frame", "popup_frame", "port_frame", "socket_frame", "tooltip_frame");
            colors.putAll(this.overrides);
            p.highlight().ifPresent(highlight -> {
                putHighlight(colors, highlight);
                put(colors, highlight, "tooltip_key_hint", "graph_wire_selected");
                if (contrastRatio(highlight, colors.get("canvas")) < 3)
                    colors.putIfAbsent("level_selected_outline", inkOn(highlight));
            });
            return Map.copyOf(colors);
        }).orElse(this.overrides);
    }

    public Optional<Palette> palette() { return palette; }
    public Map<String,Integer> overrides() { return overrides; }
    public Map<String,Integer> resolved() { return resolved; }

    @Override public boolean equals(Object other) {
        return other instanceof PathThemeColors c && palette.equals(c.palette) && overrides.equals(c.overrides);
    }

    @Override public int hashCode() { return Objects.hash(palette, overrides); }

    private static void checkRgb(int value) {
        if (value < 0 || value > 0xFFFFFF) throw Texts.error("srps.path_ui_theme.text_1");
    }

    private static void put(Map<String,Integer> roles, int color, String... names) {
        for (var name : names) roles.put(name, color);
    }

    private static void putHighlight(Map<String,Integer> roles, int highlight) {
        put(roles, highlight, "highlight", "selection_frame", "port_selected", "icon_accent",
            "level_selected", "expand_selected", "tooltip_required", "key_hint");
    }

    private static int mix(int a, int b, float amount) {
        return FastColor.ARGB32.lerp(amount, a, b) & 0xFFFFFF;
    }

    private static int inkOn(int color) {
        return contrastRatio(color, 0x211924) >= contrastRatio(color, 0xFFF8FC) ? 0x211924 : 0xFFF8FC;
    }

    private static double contrastRatio(int a, int b) {
        double x = luminance(a) + .05, y = luminance(b) + .05;
        return Math.max(x, y) / Math.min(x, y);
    }

    private static double luminance(int rgb) {
        return .2126 * linear(rgb >> 16) + .7152 * linear(rgb >> 8) + .0722 * linear(rgb);
    }

    private static double linear(int channel) {
        double c = (channel & 255) / 255.0;
        return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4);
    }
}
