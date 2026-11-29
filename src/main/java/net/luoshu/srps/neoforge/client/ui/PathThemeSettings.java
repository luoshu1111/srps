package net.luoshu.srps.neoforge.client.ui;

import com.google.common.base.Suppliers;
import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.registry.SrpsUiThemes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.luoshu.srps.neoforge.ui.ability.EditorIcon;
import net.luoshu.srps.neoforge.ui.common.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import java.util.LinkedHashMap;

public final class PathThemeSettings {
    private PathThemeSettings() {}
    public static void install(UIElement shell) {
        var toolbar=shell.select(".ability-toolbar").findFirst();
        var open=new Button() {
            @Override protected void onLayoutChanged() {
                super.onLayoutChanged();
                if(toolbar.isPresent())return;
                float reserved=getSizeWidth()+4;
                shell.select(".tree-header").forEach(header -> header.layout(l -> l.marginRight(reserved)));
            }
        };open.removeChild(open.text);open.setId("path-theme-settings");
        if(toolbar.isEmpty())open.addClass("path-theme-settings");
        open.addClass("path-icon-action").addClass("path-return-action").addClass("transition-with-text");
        open.style(s -> s.tooltips(Texts.component("srps.path_theme_settings.text_5")));
        PathVisuals.actionIcon(open,"appearance",() -> 0);
        open.setOnClick(event -> {if(event.button==0)show(shell);});
        toolbar.orElse(shell).addChild(open);PathVisuals.button(open);
    }
    public static Dialog show(UIElement shell) {
        var ui=shell.getModularUI();
        var existing=ui.select("#path-theme-dialog").findFirst().orElse(null);
        if(existing instanceof Dialog dialog)return dialog;
        var dialog = new Dialog();
        dialog.setId("path-theme-dialog");
        dialog.setClickOutsideClose(true);
        dialog.setOnClose(PathPageTransition::themePickerClosed);
        dialog.layout(layout -> layout.left(0).top(0));
        dialog.style(s -> s.zIndex(PathUiLayers.PRESETS));
        dialog.overlay.addClass("path-selector-popup");
        dialog.contentContainer.getStyle().backgroundTexture(IGuiTexture.EMPTY);
        PathVisuals.frame(dialog.overlay, false);
        var choices = new ScrollerView();
        choices.addClass("path-theme-choices");
        choices.viewPort.layout(layout -> layout.paddingAll(0));
        choices.viewPort.getStyle().backgroundTexture(IGuiTexture.EMPTY);
        choices.viewContainer.addClass("tooltip-icon-list");
        choices.verticalScroller.layout(layout -> layout.width(3));
        choices.scrollerStyle(style -> style.mode(ScrollerMode.VERTICAL)
            .horizontalScrollDisplay(ScrollDisplay.NEVER).scrollerViewStyle(0));
        var warning = new Label().setText(Texts.component("srps.path_theme_settings.text_2")).addClass("muted");
        PathUiResources.THEMES.watch(dialog, () -> showChoices(shell, dialog, choices, warning));
        dialog.contentContainer.addChildren(choices, warning);
        dialog.show(shell);
        return dialog;
    }
    private static void showChoices(UIElement shell, Dialog dialog, ScrollerView choices, UIElement warning) {
        var themes = PathUiSkin.themes();
        themes.values().removeIf(theme -> !PathUiSkin.available(theme));
        var buttons = new LinkedHashMap<ResourceLocation, Button>();
        Runnable markCurrent = () -> {
            var configured = ResourceLocation.tryParse(PathUiConfig.THEME.get());
            boolean available = themes.containsKey(configured);
            var current = available ? configured : SrpsUiThemes.DEFAULT;
            warning.setDisplay(!available);
            buttons.forEach((id, button) -> {
                var name = PathUiResources.THEMES.displayName(id, themes.get(id));
                boolean selected = id.equals(current);
                if (selected) {
                    button.addClass("selected-rule");
                } else {
                    button.removeClass("selected-rule");
                }
                var title = selected ? Texts.component("srps.theme.current", name) : name;
                var description = PathUiResources.THEMES.description(id, themes.get(id));
                if (PathUiResources.THEMES.entries().containsKey(id))
                    button.style(style -> style.tooltips(title, description, Texts.component("srps.theme_editor.edit_hint", PathKeyHints.tooltipControl())));
                else button.style(style -> style.tooltips(title, description));
            });
        };
        choices.clearAllScrollViewChildren();
        for (var id : themes.keySet()) {
            var button = new Button();
            button.removeChild(button.text);
            button.setId(id.toString()).addClass("path-theme-choice").addClass("ability-rule-choice");
            var cover = new UIElement().addClass("path-theme-cover");
            cover.setAllowHitTest(false);
            cover.getStyle().backgroundTexture(icon(id, themes.get(id)));
            button.addChild(cover);
            var assets = Suppliers.memoize(() -> PathUiSkin.prepare(themes.get(id)));
            button.addEventListener(UIEvents.MOUSE_ENTER, event -> assets.get());
            button.setOnClick(event -> {
                if (event.button != 0 || PathPageTransition.active()) return;
                var packTheme = PathUiResources.THEMES.entries().get(id);
                if (packTheme != null && Screen.hasControlDown()) {
                    dialog.close();
                    new PathThemeEditor(shell).edit(id, packTheme);
                    return;
                }
                if (id.toString().equals(PathUiConfig.THEME.get())) return;
                PathPageTransition.theme(shell, event.x, event.y, assets.get(), () -> {
                    PathUiConfig.THEME.set(id.toString());
                    PathUiConfig.SPEC.save();
                    markCurrent.run();
                });
            });
            button.getStyle().overlayTexture((graphics, mx, my, x, y, w, h, pt) -> {
                if (button.hasClass("selected-rule"))
                    PathUiIconTextures.of(PathUiSkin.current()).selectionFrame.draw(graphics, mx, my, x+1, y+1, w-2, h-2, pt);
            });
            buttons.put(id, button);
            choices.addScrollViewChild(button);
        }
        var create = EditorIcon.ADD.button("srps.theme_editor.title");
        create.setId("path-theme-add").addClass("path-theme-choice").addClass("ability-rule-choice");
        create.setOnClick(event -> {
            if (event.button != 0 || PathPageTransition.active()) return;
            dialog.close();
            new PathThemeEditor(shell).show();
        });
        choices.addScrollViewChild(create);
        int count = buttons.size() + 1;
        int columns = Math.clamp((int)(shell.getSizeWidth() - 24) / 27, 1, Math.min(5, count));
        int rows = Math.ceilDiv(count, columns);
        int visibleRows = Math.clamp((int)(shell.getSizeHeight() - 56) / 27, 1, 3);
        boolean scroll = rows > visibleRows;
        choices.scrollerStyle(style -> style.verticalScrollDisplay(scroll ? ScrollDisplay.ALWAYS : ScrollDisplay.NEVER));
        dialog.overlay.layout(layout -> layout.width(columns * 27 + 8 + (scroll ? 3 : 0)));
        choices.layout(layout -> layout.height(Math.max(1, Math.min(visibleRows, rows)) * 27 - 2));
        markCurrent.run();
    }

    private static IGuiTexture icon(ResourceLocation id, PathUiTheme theme) {
        var cover = PathUiResources.THEMES.cover(id).or(theme::backgroundImage);
        if (cover.isPresent()) return SpriteTexture.of(cover.get());
        if (id.equals(SrpsUiThemes.DEFAULT)) return PathVisuals.logo(SrpsPaths.TRAILBLAZE);
        if (id.equals(ResourceLocation.parse("srps:vanilla"))) return new ItemStackTexture(Items.GRASS_BLOCK);
        return new ColorRectTexture(theme.color("highlight", theme.color("primary_background", 0xFFD5B77B)));
    }
}
