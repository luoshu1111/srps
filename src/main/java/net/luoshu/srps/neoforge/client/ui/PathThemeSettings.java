package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.ui.common.*;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;
import net.luoshu.srps.neoforge.registry.SrpsUiThemes;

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
        var choices=PathUiSkin.themes();
        var selector=new PathSelector<ResourceLocation>();selector.setId("path-theme-selector");
        selector.setCandidates(choices.keySet().stream().filter(id -> PathUiSkin.available(choices.get(id))).toList());
        selector.setCandidateUIProvider(id -> new Label().setText(id==null?"srps.path_theme_settings.text_3":choices.get(id).name()).addClass("path-selector-option"));
        selector.setSelected(choices.entrySet().stream().filter(entry -> entry.getValue().equals(PathUiSkin.current()))
            .map(Map.Entry::getKey).findFirst().orElse(SrpsUiThemes.DEFAULT),false);
        selector.setOnValueChanged(id -> {
            if(id!=null && !id.toString().equals(PathUiConfig.THEME.get()))PathPageTransition.theme(shell,() -> {
                PathUiConfig.THEME.set(id.toString());PathUiConfig.SPEC.save();
            });
        });
        dialog.contentContainer.addChild(selector);
        if(!choices.containsKey(ResourceLocation.tryParse(PathUiConfig.THEME.get())) || !PathUiSkin.available(choices.getOrDefault(ResourceLocation.tryParse(PathUiConfig.THEME.get()),PathUiSkin.current())))
            dialog.contentContainer.addChild(new Label().setText(Texts.component("srps.path_theme_settings.text_2")).addClass("muted"));
        var close=new Button().setText(Texts.component("srps.path_theme_settings.text_1"));close.setId("path-theme-done");close.setOnClick(event -> {if(event.button==0)dialog.close();});
        dialog.buttonContainer.addChild(close);
        PathUiSupport.decorateButtons(dialog);PathVisuals.frame(dialog.overlay,false);
        dialog.show(ui);return dialog;
    }
}
