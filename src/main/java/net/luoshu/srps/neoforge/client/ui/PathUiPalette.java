package net.luoshu.srps.neoforge.client.ui;

import java.util.Locale;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;

final class PathUiPalette {
    private final PathUiTheme theme;
    private final StringBuilder rules = new StringBuilder();

    private PathUiPalette(PathUiTheme theme) {
        this.theme = theme;
    }

    static String rules(PathUiTheme theme) {
        var palette = new PathUiPalette(theme);
        theme.backgroundImage().ifPresent(image -> palette.rules.append(".path-theme-decoration { background: sprite(")
            .append(image).append("); }\n"));
        palette.surfaces();
        palette.controls();
        palette.labels();
        return palette.rules.toString();
    }

    private void rule(String role, String selectors, String declarations) {
        var rgb = theme.colors().get(role);
        if (rgb == null) return;
        var hex = String.format(Locale.ROOT, "%06x", rgb);
        rules.append(selectors).append(" { ").append(declarations.replace("$", hex)).append("; }\n");
    }

    private void background(String role, String selectors) {
        paint(role, selectors, "background: $", "rect($)");
    }

    private void border(String role, String selectors) {
        paint(role, selectors, "overlay: $", "border(-1, $)");
    }

    private void paint(String role, String selectors, String declaration, String solid) {
        paint(role, selectors, declaration, solid, 255, null);
    }

    private void paint(String role, String selectors, String declaration, String solid, int defaultAlpha, Integer defaultRgb) {
        paint(role, selectors, declaration, solid, defaultAlpha, defaultRgb, theme.opacity().get(role));
    }

    private void paint(String role, String selectors, String declaration, String solid, int defaultAlpha, Integer defaultRgb, Float opacity) {
        var image = theme.images().get(role);
        var rgb = theme.colors().get(role);
        if (rgb == null && opacity != null) rgb = defaultRgb;
        if (image == null && rgb == null) return;
        int alpha = opacity == null ? defaultAlpha : Math.round(opacity * 255);
        String texture;
        if (image != null) {
            texture = "sprite(" + image + ")";
            if (alpha != 255) texture += String.format(Locale.ROOT, " color(#%02xffffff)", alpha);
        } else {
            String color = alpha == 255 ? String.format(Locale.ROOT, "#%06x", rgb) : String.format(Locale.ROOT, "#%02x%06x", alpha, rgb);
            texture = solid.replace("$", color);
        }
        rules.append(selectors).append(" { ").append(declaration.replace("$", texture)).append("; }\n");
    }

    private void text(String role, String selectors) {
        rule(role, selectors, "text-color: #$");
    }

    private void buttonStates(String base, String hover, String pressed, String selectors) {
        paint(base, selectors, "base-background: $", "rect($)");
        paint(hover, selectors, "hover-background: $", "rect($)");
        paint(pressed, selectors, "pressed-background: $", "rect($)");
    }

    private void surfaces() {
        var shells = "#imaginary-energy-shell, #paths-shell, #skill-tree-shell, #ability-shell";
        paint("page_background", shells, "background: $", "rect($)", 245, 0x080D13);
        background("page_background", "#imaginary-energy-shell.path-solid, #paths-shell.path-solid, #skill-tree-shell.path-solid, #ability-shell.path-solid");
        background("panel", ".path-themed.path-themed .dossier, .path-themed.path-themed .path-actions, .path-themed.path-themed .path-detail-tools, .path-themed.path-themed .path-preview");
        var nodes = ".path-themed.path-themed .ability-detector-card, .path-themed.path-themed .graph-node:not(.ability-over-budget)";
        background("panel", nodes);
        background("node_background", nodes);
        paint("panel", ".path-themed .path-picker-dialog .__dialog_overlay__, .path-themed .path-picker-dialog .__dialog_title__, "
            + ".path-themed .path-picker-dialog .__dialog_content-container__, .path-themed .path-picker-dialog .__dialog_button-container__",
            "background: $ !important", "rect($)");
        background("canvas", ".path-themed.path-themed .skill-tree, .path-themed.path-themed .ability-canvas, .path-themed.path-themed .path-preview-view, .path-themed.path-themed .path-snapshot-canvas");
        rule("grid_line", ".skill-tree", "grid-line-color: #08$");
        rule("grid_line", ".ability-canvas", "grid-line-color: #16$");
        rule("grid_accent", ".skill-tree", "grid-accent-color: #12$");
        rule("grid_accent", ".ability-canvas", "grid-accent-color: #24$");
        var popups = ".path-themed .graph-palette, #ability-link-editor, #graph-parameter-popup, .path-themed .path-selector-popup";
        background("popup_background", popups);
        background("popup_background", ".graph-palette-scroll .__scroller_view_view-port__");
        background("divider", ".path-action-divider");
        background("socket_background", ".path-themed .ability-rule-socket");
        var tooltip = ".ability-tooltip:not(.danger-tooltip)";
        paint("tooltip_background", ".ability-tooltip.reference-tooltip", "background: $", "rect($)", 198, 0x0D151F);
        paint("tooltip_background", tooltip + ":not(.reference-tooltip)", "background: $", "rect($)", 255, 0x0D151F,
            theme.opacity().get("path_tooltip_background"));
        paint("tooltip_header", tooltip + " .ability-tooltip-header", "background: $", "rect($)", 255, 0x18222C);
        paint("tooltip_section", tooltip + " .ability-tooltip-parameter-copy, " + tooltip + " .ability-tooltip-affinities, " + tooltip + " .ability-tooltip-footer",
            "background: $", "rect($)", 255, 0x18222C);
        background("tooltip_divider", ".ability-tooltip .ability-tooltip-divider");
        border("frame", ".path-themed .path-page-frame, .path-themed .path-panel-frame, .path-themed .path-button-frame");
        border("page_frame", ".path-themed .path-page-frame");
        border("panel_frame", ".path-themed .path-panel-frame");
        border("button_frame", ".path-themed .path-button-frame");
        border("node_frame", ".path-themed .ability-detector-card, .path-themed .graph-node:not(.ability-over-budget)");
        border("node_icon_frame", ".graph-node-icon, .graph-preview-icon, .path-themed .graph-choice, .path-themed .ability-rule-choice");
        border("node_icon_disabled_frame", ".path-themed .graph-choice.__disabled__, .path-themed .ability-rule-choice.__disabled__");
        border("socket_frame", ".path-themed .ability-rule-socket");
        border("tooltip_frame", ".path-themed " + tooltip);
        border("port_frame", ".path-themed .ability-port");
        border("selection_frame", ".path-themed .graph-setting-choice.selected-rule, .path-themed .ability-rule-choice.selected-rule, .path-themed .graph-choice.selected-rule, .path-themed .anchor-cell.selected-rule");
        border("popup_frame", popups);
    }

    private void controls() {
        buttonStates("button_background", "button_hover", "button_pressed", "button");
        buttonStates("button_disabled", "button_disabled", "button_disabled", "button.__disabled__");
        var choice = ".path-themed .graph-setting-choice:not(.__disabled__)";
        buttonStates("button_background", "button_hover", "button_pressed", choice + ":not(.selected-rule)");
        buttonStates("button_disabled", "button_disabled", "button_disabled", ".path-themed .graph-setting-choice.__disabled__");
        paint("button_hover", ".path-return-action", "hover-background: $", "rect($)");
        paint("button_pressed", ".path-return-action", "pressed-background: $", "rect($)");
        var primary = ".primary-action:not(.__disabled__), .path-upgrade-action:not(.__disabled__), .preset-primary:not(.__disabled__), "
            + ".selected-info-tab:not(.__disabled__), .graph-category.selected-category:not(.__disabled__), .graph-show-compatible.selected-category:not(.__disabled__), "
            + choice + ".selected-rule";
        buttonStates("primary_background", "primary_hover", "primary_pressed", primary);
        buttonStates("node_icon_background", "node_icon_hover", "node_icon_pressed",
            ".ability-square:not(.graph-choice-icon):not(.anchor-cell):not(.__disabled__):not(.selected-rule), .ability-rule-choice:not(.__disabled__):not(.selected-rule)");
        var lockedIcons = ".graph-choice.__disabled__, .ability-rule-choice.__disabled__";
        buttonStates("node_icon_disabled", "node_icon_disabled", "node_icon_disabled", lockedIcons);
        buttonStates("node_icon_selected", "node_icon_hover", "node_icon_pressed", ".ability-rule-choice.selected-rule:not(.__disabled__)");
        if (theme.colors().containsKey("icon_disabled_tint") || !theme.icons().isEmpty() || PathUiIconTextures.customInks(theme))
            rules.append(".path-themed .graph-choice.__disabled__ { color: #ffffff; }\n");
        var inputs = ".graph-search, .conversion-input, .path-selector";
        background("input_background", inputs);
        var choiceList = ".path-themed .graph-setting-choices .__scroller_view_view-port__";
        background("input_background", choiceList);
        border("input_frame", choiceList);
        paint("input_background", "#ability-preset-name, .preset-selector", "background: $ !important", "rect($)");
        border("input_frame", inputs + ", #ability-preset-name, .preset-selector");
        text("input_text", inputs + ", #ability-preset-name, .path-selector-option");
        var thumb = "scroller-horizontal .__scroller_scroll_bar__, scroller-vertical .__scroller_scroll_bar__";
        paint("scroll_track", ".__scroller_scroll_container__", "background: $ !important", "rect($)");
        paint("scroll_thumb", thumb, "base-background: $ !important", "rect($)");
        paint("scroll_hover", thumb, "hover-background: $ !important", "rect($)");
        paint("scroll_pressed", thumb, "pressed-background: $ !important", "rect($)");
        var port = ".path-themed.path-themed .ability-port";
        buttonStates("port", "port_hover", "port_pressed", port);
        buttonStates("port_selected", "port_selected", "port_selected", port + ".selected-source");
        buttonStates("port_disconnect", "port_disconnect", "port_disconnect", port + ".disconnect-pending");
        var slider = ".path-themed.path-themed .ability-slider ";
        background("slider_track", slider + ".__slider_track__");
        background("slider_fill", slider + ".__slider_fill__");
        buttonStates("slider_handle", "slider_hover", "slider_pressed", slider + ".__slider_handle__");
        background("slider_tick", ".path-themed.path-themed .ability-slider-tick");
    }

    private void labels() {
        text("text", "label, .dossier-points, .stat-value, .ability-status, .unlock-description, .path-info-line");
        text("title_text", ".page-heading, .tree-heading, .center-heading, .path-preview-heading, .ability-node-heading, .unlock-heading");
        text("muted_text", ".muted, .micro, .menu-status, .conversion-hint, .unlock-note, .path-info-note, .ability-node-note, .ability-local-hint, .branch-feedback");
        text("button_text", "button .__button_text__, .path-themed .graph-setting-choice:not(.__disabled__):not(.selected-rule) .__button_text__");
        text("primary_text", ".primary-action:not(.__disabled__) .__button_text__, .preset-primary:not(.__disabled__) .__button_text__, "
            + ".selected-info-tab:not(.__disabled__) .__button_text__, .graph-category.selected-category:not(.__disabled__) .__button_text__, "
            + ".graph-show-compatible.selected-category:not(.__disabled__) .__button_text__, .path-themed .graph-setting-choice:not(.__disabled__).selected-rule .__button_text__");
        text("button_disabled_text", "button.__disabled__ .__button_text__, .path-themed .graph-setting-choice.__disabled__ .__button_text__");
        text("node_title", ".ability-detector-card .ability-node-heading, .graph-node:not(.ability-over-budget) .graph-node-title, .graph-preview-title");
        text("node_text", ".ability-detector-card .ability-node-note, .graph-node .ability-node-note, .graph-placement-preview .ability-node-note");
        text("budget_text", ".ability-interface-budget, .ability-tooltip .ability-tooltip-budget");
        text("level_text", ".level-label");
        text("highlight", ".graph-finish-preview");
        text("milestone_text", ".milestone-label");
        var tooltip = ".ability-tooltip:not(.danger-tooltip):not(.path-warning-tooltip) ";
        text("tooltip_title", tooltip + ".ability-tooltip-title");
        text("tooltip_text", tooltip + ".ability-tooltip-copy, " + tooltip + ".ability-tooltip-provided");
        text("tooltip_hint", tooltip + ".ability-tooltip-hint");
        text("tooltip_required", tooltip + ".ability-tooltip-required");
    }
}
