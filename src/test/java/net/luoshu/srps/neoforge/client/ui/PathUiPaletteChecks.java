package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.style.HierarchicalStyleMatcher;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleRule;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;

public final class PathUiPaletteChecks {
    public static void run() {
        var theme = new PathUiTheme("example.theme.test", PathUiTheme.BASE_STYLESHEET, ResourceLocation.parse("srps:plain"),
            Map.of("frame", 0x123456, "tooltip_background", 0x245678, "tooltip_frame", 0x356789, "tooltip_title", 0x46789A),
            List.of());
        var palette = Stylesheet.parse(PathUiPalette.rules(theme));
        require(palette, ".ability-tooltip.reference-tooltip", "background", "rect(#c6245678)");
        require(palette, ".ability-tooltip:not(.danger-tooltip):not(.reference-tooltip)", "background", "rect(#245678)");
        require(palette, ".path-themed .ability-tooltip:not(.danger-tooltip)", "overlay", "border(-1, #356789)");
        require(palette, ".ability-tooltip:not(.danger-tooltip):not(.path-warning-tooltip) .ability-tooltip-title", "text-color", "#46789a");
        require(palette, ".path-themed .path-panel-frame", "overlay", "border(-1, #123456)");
        var frameOnly = new PathUiTheme(theme.name(), theme.stylesheet(), theme.renderer(), Map.of("button_frame", 0xECABCD), List.of());
        var single = Stylesheet.parse(PathUiPalette.rules(frameOnly));
        if (single.rules.size() != 1 || single.rules.getFirst().properties.size() != 1)
            throw new AssertionError("button_frame_must_not_replace_background_or_text");
        require(single, ".path-themed .path-button-frame", "overlay", "border(-1, #ecabcd)");
        imagesAndIcons();
        compactPalettes();
        authoredOverrides();
    }

    private static void authoredOverrides() {
        var id = ResourceLocation.parse("example:lss/themes/override.lss");
        var authored = Stylesheet.parse("""
            .ability-slider .__slider_handle__ { base-background: rect(#123456); }
            .graph-setting-choice { base-background: rect(#223344); }
            .graph-setting-choice.selected-rule { base-background: rect(#334455); }
            .ability-tooltip { background: rect(#80112233); }
            .ability-tooltip { background: rect(#80445566); }
            .path-card { pressed-background: rect(#123456, 2, 1, var(--srps-highlight)); }
            """);
        var manager = StylesheetManager.INSTANCE;
        manager.registerBuiltinStylesheet(id, authored);
        try {
            var theme = PathUiTheme.PACK_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"name":"example.theme.test","palette":"pink","stylesheet":"example:lss/themes/override.lss"}
                """)).getOrThrow();
            var sheets = PathUiSkin.stylesheets(theme);
            var overrides = sheets.getLast();
            int highestDefault = sheets.stream().limit(sheets.size() - 1).flatMap(sheet -> sheet.rules.stream())
                .mapToInt(StyleRule::getSpecificity).max().orElseThrow();
            if (overrides.rules.size() != authored.rules.size() ||
                overrides.rules.stream().anyMatch(rule -> rule.getSpecificity() <= highestDefault))
                throw new AssertionError("ordinary_pack_rules_must_override_palette_defaults");
            var rules = overrides.rules;
            if (rules.get(2).getSpecificity() <= rules.get(1).getSpecificity() ||
                rules.get(3).getSpecificity() != rules.get(4).getSpecificity() || rules.get(3).sourceOrder >= rules.get(4).sourceOrder)
                throw new AssertionError("pack_selector_specificity_and_source_order");
            var special = PathUiTheme.PACK_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"name":"example.theme.test","stylesheet":"example:lss/themes/override.lss",
                 "palette":{"accent":"blue","highlight":"F6F172"},
                 "colors":{"level_selected":"97751B","tooltip_key_hint":"094C77","key_hint":"0F5C86",
                           "tooltip_required":"094C77","canvas":"EFEFEF"}}
                """)).getOrThrow();
            for (var role : List.of("level_selected", "key_hint", "tooltip_key_hint", "tooltip_required", "selection_frame",
                "expand_selected", "graph_wire_selected", "port_selected", "icon_accent"))
                if (special.color(role, 0) != 0xF6F172) throw new AssertionError("shared_highlight_" + role);
            if (!special.colors().containsKey("level_selected_outline")) throw new AssertionError("pale_ring_needs_outline");
            require(PathUiSkin.stylesheets(special).getLast(), ".path-card", "pressed-background", "rect(#123456, 2, 1, #f6f172)");
            require(overrides, ".path-card", "pressed-background", "rect(#123456, 2, 1, " + hex(theme,"highlight") + ")");
            require(authored, ".path-card", "pressed-background", "rect(#123456, 2, 1, var(--srps-highlight))");
        } finally {
            manager.unregisterBuiltinStylesheet(id);
        }
    }

    private static void compactPalettes() {
        var codec = PathUiTheme.PACK_CODEC;
        var json = JsonParser.parseString("""
            {"name":"example.theme.test","palette":"pink"}
            """).getAsJsonObject();
        var theme = codec.parse(JsonOps.INSTANCE, json).getOrThrow();
        if (!theme.equals(new PathUiTheme("example.theme.test", DyeColor.PINK)) ||
            !theme.equals(PathUiTheme.CODEC.parse(JsonOps.INSTANCE, PathUiTheme.CODEC.encodeStart(JsonOps.INSTANCE,theme).getOrThrow()).getOrThrow()))
            throw new AssertionError("java_and_synced_palettes_must_match_pack");
        var encoded = codec.encodeStart(JsonOps.INSTANCE, theme).getOrThrow();
        if (!json.equals(encoded) || !theme.equals(codec.parse(JsonOps.INSTANCE, encoded).getOrThrow()))
            throw new AssertionError("compact_palette_must_round_trip_without_expanding");
        var sheet = Stylesheet.parse(PathUiPalette.rules(theme));
        var list = ".path-themed .graph-setting-choices .__scroller_view_view-port__";
        var choice = ".path-themed .graph-setting-choice:not(.__disabled__)";
        require(sheet, list, "background", "rect(" + hex(theme,"input_background") + ")");
        require(sheet, list, "overlay", "border(-1, " + hex(theme,"input_frame") + ")");
        require(sheet, choice + ":not(.selected-rule)", "base-background", "rect(" + hex(theme,"button_background") + ")");
        require(sheet, choice + ":not(.selected-rule) .__button_text__", "text-color", hex(theme,"button_text"));
        require(sheet, choice + ".selected-rule", "base-background", "rect(" + hex(theme,"primary_background") + ")");
        require(sheet, choice + ".selected-rule", "hover-background", "rect(" + hex(theme,"primary_hover") + ")");
        require(sheet, choice + ".selected-rule .__button_text__", "text-color", hex(theme,"primary_text"));
        require(sheet, ".path-themed .graph-setting-choice.selected-rule", "overlay", "border(-1, " + hex(theme,"selection_frame") + ")");
        require(sheet, ".path-themed .graph-setting-choice.__disabled__", "base-background", "rect(" + hex(theme,"button_disabled") + ")");
        json.add("palette", JsonParser.parseString("""
            {"accent":"#338877","surface":"FFFFFF","frame":"445566","highlight":"112233"}
            """));
        json.add("colors", JsonParser.parseString("""
            {"input_background":"abcdef","title_text":"yellow","tooltip_frame":"334455"}
            """));
        var light = codec.parse(JsonOps.INSTANCE, json).getOrThrow();
        if (light.colors().get("input_background") != 0xABCDEF || light.colors().get("selection_frame") != 0x112233 ||
            light.colors().get("input_frame") != 0x445566 || light.colors().get("tooltip_frame") != 0x334455 ||
            light.colors().get("panel") != 0xFFFFFF || light.colors().get("text") >= 0x808080 ||
            light.colors().get("title_text") != (DyeColor.YELLOW.getTextureDiffuseColor() & 0xFFFFFF))
            throw new AssertionError("palette_seeds_and_explicit_overrides");
        var roundTrip = codec.encodeStart(JsonOps.INSTANCE, light).getOrThrow();
        if (!light.equals(codec.parse(JsonOps.INSTANCE, roundTrip).getOrThrow()) ||
            roundTrip.getAsJsonObject().getAsJsonObject("colors").size() != 3)
            throw new AssertionError("only_authored_colors_should_be_encoded");
        json.addProperty("palette","unknown_dye");
        if (codec.parse(JsonOps.INSTANCE,json).isSuccess()) throw new AssertionError("unknown_dye_accepted");
        json.remove("palette");
        if (codec.parse(JsonOps.INSTANCE,json).getOrThrow().colors().size() != 3)
            throw new AssertionError("sparse_legacy_palette_was_expanded");
    }

    private static String hex(PathUiTheme theme, String role) {
        return String.format(Locale.ROOT, "#%06x", theme.colors().get(role));
    }

    public static void checkPackIcons() throws IOException {
        var theme = new PathUiTheme("example.theme.test", PathUiTheme.BASE_STYLESHEET, ResourceLocation.parse("srps:plain"),
            Map.of("icon_outline", 0x301929, "icon_shadow", 0x995C7A, "icon_midtone", 0xDC92B1,
                "icon_highlight", 0xFFE6F0, "icon_accent", 0xF5C495,
                "node_icon_background", 0x372434, "node_icon_disabled", 0x30212D), List.of());
        var colors = PathUiIconTextures.replacements(theme);
        if (colors.size() != 5) throw new AssertionError("five_icon_inks");
        for (var path : List.of("ability_rules/hit", "ability_nodes/constant")) {
            try (var stream = PathUiPaletteChecks.class.getResourceAsStream("/assets/srps/textures/ui/" + path + ".png");
                 var source = NativeImage.read(stream);
                 var tinted = source.mappedCopy(pixel -> PathUiIconTextures.recolor(pixel, colors))) {
                int changed = 0;
                for (int y = 0; y < source.getHeight(); y++) for (int x = 0; x < source.getWidth(); x++) {
                    int before = source.getPixelRGBA(x,y), after = tinted.getPixelRGBA(x,y);
                    if ((before >>> 24) != (after >>> 24)) throw new AssertionError("icon_alpha:" + path);
                    if ((before >>> 24) != 0 && before != after) changed++;
                }
                if (changed == 0) throw new AssertionError("missing_icon_inks:" + path);
            }
        }
        var sheet = Stylesheet.parse(PathUiPalette.rules(theme));
        require(sheet, ".ability-rule-choice:not(.__disabled__):not(.selected-rule)", "base-background", "rect(#372434)");
        require(sheet, ".graph-choice.__disabled__", "base-background", "rect(#30212d)");
        require(sheet, ".path-themed .graph-choice.__disabled__", "color", "#ffffff");
    }

    private static void imagesAndIcons() {
        var json = JsonParser.parseString("""
            {"name":"example.theme.test","colors":{"tooltip_background":"245678","icon_midtone":"F68DA1","button_frame":"123456"},
             "images":{"button_frame":"example:frame.png","button_hover":"example:hover.png","tooltip_background":"example:glass.png"},
             "icons":{"srps:textures/ui/ability_rules/hit.png":"example:hit.png"},
             "opacity":{"tooltip_background":0.5,"tooltip_header":0,"tooltip_section":1}}
            """).getAsJsonObject();
        var theme = PathUiTheme.PACK_CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        var sheet = Stylesheet.parse(PathUiPalette.rules(theme));
        require(sheet, ".path-themed .path-button-frame", "overlay", "sprite(example:frame.png)");
        require(sheet, "button", "hover-background", "sprite(example:hover.png)");
        var tooltip = ".ability-tooltip:not(.danger-tooltip)";
        var pathTooltip = tooltip + ":not(.reference-tooltip)";
        require(sheet, ".ability-tooltip.reference-tooltip", "background", "sprite(example:glass.png) color(#80ffffff)");
        require(sheet, pathTooltip, "background", "sprite(example:glass.png)");
        require(sheet, tooltip + " .ability-tooltip-header", "background", "rect(#0018222c)");
        for (var section : List.of("parameter-copy", "affinities", "footer"))
            require(sheet, tooltip + " .ability-tooltip-" + section, "background", "rect(#18222c)");
        var colors = PathUiIconTextures.replacements(theme);
        if (PathUiIconTextures.recolor(0x80C5B49D, colors) != 0x80A18DF6 ||
            PathUiIconTextures.recolor(0x00C5B49D, colors) != 0x00C5B49D ||
            PathUiIconTextures.recolor(0xFFF5EFE4, colors) != 0xFFF5EFE4 ||
            PathUiIconTextures.recolor(0xFF123456, colors) != 0xFF123456)
            throw new AssertionError("native_rgba_palette_must_preserve_alpha_and_other_pigments");
        if (!ResourceLocation.parse("example:hit.png").equals(theme.icons().get(ResourceLocation.parse("srps:textures/ui/ability_rules/hit.png"))))
            throw new AssertionError("per_texture_icon_override");
        var encoded = PathUiTheme.PACK_CODEC.encodeStart(JsonOps.INSTANCE, theme).getOrThrow();
        if (!theme.equals(PathUiTheme.PACK_CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow()))
            throw new AssertionError("image_and_alpha_round_trip");
        json.getAsJsonObject("opacity").addProperty("path_tooltip_background", 0.25);
        var split = Stylesheet.parse(PathUiPalette.rules(PathUiTheme.PACK_CODEC.parse(JsonOps.INSTANCE, json).getOrThrow()));
        require(split, pathTooltip, "background", "sprite(example:glass.png) color(#40ffffff)");
        require(split, ".ability-tooltip.reference-tooltip", "background", "sprite(example:glass.png) color(#80ffffff)");
        json.getAsJsonObject("opacity").addProperty("tooltip_background", 1.1);
        if (PathUiTheme.PACK_CODEC.parse(JsonOps.INSTANCE, json).isSuccess()) throw new AssertionError("invalid_opacity");
    }

    private static void require(Stylesheet sheet, String selector, String property, String expected) {
        var key = PropertyRegistry.byName(property);
        var groups = HierarchicalStyleMatcher.parse(selector).getSelectorGroups();
        var rule = sheet.rules.stream().filter(candidate -> candidate.matcher.getSelectorGroups().equals(groups) && candidate.properties.containsKey(key))
            .findFirst().orElseThrow(() -> new AssertionError(selector + ": " + property));
        var actual = rule.properties.get(key).rawValue;
        if (!expected.equals(actual)) throw new AssertionError(property + ": " + actual);
    }
}
