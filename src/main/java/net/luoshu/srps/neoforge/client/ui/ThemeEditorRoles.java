package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule;
import net.luoshu.srps.neoforge.ui.theme.PathThemeColors;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;

final class ThemeEditorRoles {
    enum Section {
        GENERAL, COLORS, IMAGES, ICONS, PATTERNS, FILES, LANGUAGES;
        Component label() { return Texts.component("srps.theme_editor.section." + name().toLowerCase(Locale.ROOT)); }
    }

    private static final List<String> GENERAL = List.of("background_image", "solid_background", "animated",
        "blur_tooltip_background", "use_palette", "stylesheet", "renderer", "cover", "description", "name_key");

    static final List<String> SURFACES = List.of(
        "page_background", "panel", "node_background", "canvas", "popup_background",
        "divider", "socket_background", "tooltip_background", "tooltip_header", "tooltip_section",
        "tooltip_divider", "frame", "page_frame", "panel_frame", "button_frame",
        "node_frame", "node_icon_frame", "node_icon_disabled_frame", "socket_frame", "tooltip_frame",
        "port_frame", "selection_frame", "popup_frame", "button_background", "button_hover",
        "button_pressed", "button_disabled", "primary_background", "primary_hover", "primary_pressed",
        "node_icon_background", "node_icon_hover", "node_icon_pressed", "node_icon_disabled", "node_icon_selected",
        "input_background", "input_frame", "scroll_track", "scroll_thumb", "scroll_hover",
        "scroll_pressed", "port", "port_hover", "port_pressed", "port_selected",
        "port_disconnect", "slider_track", "slider_fill", "slider_handle", "slider_hover",
        "slider_pressed", "slider_tick");

    private static final List<String> PATTERNS = List.of("path_logo", "emblem", "watermark", "tooltip_watermark",
        "galaxy_logo", "galaxy_emblem", "action_icon");

    private static final List<String> EXTRA_COLORS = List.of("accent", "watermark", "tooltip_watermark", "galaxy_logo",
        "galaxy_emblem", "icon_tint", "icon_hover_tint", "icon_selected_tint", "wheel_hover", "wheel_surface",
        "graph_wire", "graph_wire_selected", "tooltip_key_hint", "level_selected_outline");

    private final Minecraft client = Minecraft.getInstance();
    private final Map<String, Component> iconNames = new TreeMap<>();

    Set<String> keys(Section section, ThemeEditorData data, Supplier<PathThemeColors.Palette> palette) {
        var keys = new LinkedHashSet<String>();
        switch (section) {
            case GENERAL -> {
                keys.addAll(GENERAL);
                if (data.editingId != null) keys.removeAll(List.of("cover", "description"));
            }
            case COLORS -> {
                var known = new TreeSet<>(new PathThemeColors(Optional.of(palette.get()), Map.of()).resolved().keySet());
                known.addAll(EXTRA_COLORS);
                known.addAll(SURFACES);
                keys.addAll(data.colors.keySet());
                keys.addAll(known);
            }
            case IMAGES -> {
                keys.addAll(data.images.keySet());
                keys.addAll(SURFACES);
            }
            case PATTERNS -> { keys.addAll(data.inverted); keys.addAll(PATTERNS); }
            case ICONS -> {
                data.icons.keySet().forEach(id -> keys.add(id.toString()));
                if (iconNames.isEmpty()) {
                    for (var trigger : PathAbilityRule.Trigger.values())
                        iconNames.putIfAbsent(trigger.icon().toString(), Texts.component(trigger.displayName()));
                    for (var kind : PathAbilityDesign.Kind.availableTypes())
                        iconNames.putIfAbsent(kind.definition().icon().toString(), Texts.component(kind.label()));
                    client.getResourceManager().listResources("textures/ui", id -> id.getPath().endsWith(".png")
                        && (id.getPath().contains("/ability_rules/") || id.getPath().contains("/ability_nodes/")))
                        .keySet().forEach(id -> iconNames.putIfAbsent(id.toString(), Component.literal(iconName(id))));
                }
                keys.addAll(iconNames.keySet());
            }
            case FILES -> data.files.keySet().forEach(id -> keys.add(id.toString()));
            case LANGUAGES -> {
                keys.add(client.getLanguageManager().getSelected());
                keys.addAll(data.translations.keySet());
                keys.addAll(client.getLanguageManager().getLanguages().keySet());
            }
        }
        return keys;
    }

    Component label(Section section, String key) {
        if (section == Section.ICONS)
            return iconNames.getOrDefault(key, Component.literal(iconName(ResourceLocation.parse(key))));
        if (section == Section.LANGUAGES) {
            var language = client.getLanguageManager().getLanguages().get(key);
            return language == null ? Component.literal(key) : Component.literal(language.name());
        }
        return label(key);
    }

    static Component label(String role) {
        String key = "srps.theme_editor.role." + role;
        return Language.getInstance().has(key) ? Texts.component(key) : Component.literal(role);
    }

    private static String iconName(ResourceLocation id) {
        var path = id.getPath();
        int start = path.lastIndexOf('/') + 1;
        return path.substring(start).replaceFirst("\\.png$", "");
    }
}
