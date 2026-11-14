package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.ui.common.PathSelector;
import net.luoshu.srps.neoforge.ui.common.PathUiLayers;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.minecraft.resources.ResourceLocation;

public final class PathThemeSettings {
    private PathThemeSettings() {}
    public static void install(UIElement shell) {
        var open=new Button() {
            @Override protected void onLayoutChanged() {
                super.onLayoutChanged();
                float reserved=Math.max(34,getSizeWidth()+4);
                shell.select(".tree-header").forEach(header -> header.layout(l -> l.marginRight(reserved)));
            }
        }.setText(Texts.component("srps.path_theme_settings.text_5"));open.setId("path-theme-settings");open.addClass("path-theme-settings").addClass("transition-with-text");
        open.setOnClick(event -> {if(event.button==0)show(shell);});
        shell.addChild(open);PathVisuals.button(open);
    }
    public static Dialog show(UIElement shell) {
        var ui=shell.getModularUI();
        var existing=ui.select("#path-theme-dialog").findFirst().orElse(null);
        if(existing instanceof Dialog dialog)return dialog;
        var dialog=new Dialog();dialog.setId("path-theme-dialog");dialog.setTitle(Texts.format("srps.path_theme_settings.text_4"));
        dialog.style(s -> s.zIndex(PathUiLayers.PRESETS));
        var choices=PathUiSkin.themes();
        var selector=new PathSelector<ResourceLocation>();selector.setId("path-theme-selector");
        selector.setCandidates(choices.keySet().stream().filter(id -> PathUiSkin.available(choices.get(id))).toList());
        selector.setCandidateUIProvider(id -> new Label().setText(id==null?"srps.path_theme_settings.text_3":choices.get(id).name()).addClass("path-selector-option"));
        selector.setSelected(choices.entrySet().stream().filter(entry -> entry.getValue().equals(PathUiSkin.current()))
            .map(java.util.Map.Entry::getKey).findFirst().orElse(net.luoshu.srps.neoforge.registry.SrpsUiThemes.DEFAULT),false);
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
