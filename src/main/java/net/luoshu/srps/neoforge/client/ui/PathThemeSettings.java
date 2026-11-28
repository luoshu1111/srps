package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.ui.common.*;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.List;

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
        var dialog=new Dialog();dialog.setId("path-theme-dialog");dialog.addClass("path-picker-dialog");dialog.setTitle(Texts.format("srps.path_theme_settings.text_4"));
        dialog.style(s -> s.zIndex(PathUiLayers.PRESETS));
        var selector=new PathSelector<ResourceLocation>();selector.setId("path-theme-selector");
        var warning = new Label().setText(Texts.component("srps.path_theme_settings.text_2")).addClass("muted");
        PathUiResources.THEMES.watch(dialog, ignored -> {
            var names = new LinkedHashMap<ResourceLocation, String>();
            PathUiSkin.themes().forEach((id, theme) -> {
                if (PathUiSkin.available(theme)) names.put(id, theme.name());
            });
            var configured = ResourceLocation.tryParse(PathUiConfig.THEME.get());
            options(selector, names, "srps.path_theme_settings.text_3", configured);
            warning.setDisplay(!names.containsKey(configured));
        });
        selector.setOnValueChanged(id -> {
            if(id!=null && !id.toString().equals(PathUiConfig.THEME.get()))PathPageTransition.theme(shell,() -> {
                PathUiConfig.THEME.set(id.toString());PathUiConfig.SPEC.save();warning.setDisplay(false);
            });
        });
        var pages = new PathSelector<ResourceLocation>();
        pages.setId("path-pack-pages");
        PathUiResources.PAGES.watch(dialog, entries -> {
            var names = new LinkedHashMap<ResourceLocation, String>();
            entries.forEach((id, page) -> names.put(id, page.title()));
            options(pages, names, "srps.ui_pack.pages", null);
            pages.setDisplay(!names.isEmpty());
        });
        pages.setOnValueChanged(id -> {
            if (id != null) {
                pages.setValue(null, false);
                PathPackPage.open(dialog, id);
            }
        });
        dialog.contentContainer.addChildren(selector, warning, pages);
        dialog.addExternalElement(selector.dialog);
        dialog.addExternalElement(pages.dialog);
        var close=new Button().setText(Texts.component("srps.path_theme_settings.text_1"));close.setId("path-theme-done");close.setOnClick(event -> {if(event.button==0)dialog.close();});
        dialog.buttonContainer.addChild(close);
        PathUiSupport.decorateButtons(dialog);PathVisuals.frame(dialog.overlay,false);
        dialog.show(ui);return dialog;
    }
    private static void options(PathSelector<ResourceLocation> selector, Map<ResourceLocation, String> names,
                                String placeholder, ResourceLocation selected) {
        selector.setCandidateUIProvider(id -> new Label().setText(Texts.component(
            id == null ? placeholder : names.getOrDefault(id, placeholder))).addClass("path-selector-option"));
        selector.setCandidates(List.copyOf(names.keySet()));
        selector.setValue(names.containsKey(selected) ? selected : null, false);
    }
}
