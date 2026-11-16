package net.luoshu.srps.neoforge.ui.common;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.ui.energy.ImaginaryEnergyMenu;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

public final class MainPageNavigation {
    private MainPageNavigation() {}

    public static UIElement create(Player player, boolean energy, Component[] message) {
        var navigation = new UIElement().setId("main-page-navigation");
        navigation.addClass("transition-with-text");
        navigation.style(style -> style.zIndex(PathUiLayers.DROPDOWN));
        var toggle = new Button();
        toggle.setId("main-navigation-toggle");
        toggle.removeChild(toggle.text);
        toggle.addClass("path-icon-action").addClass("path-return-action");
        toggle.style(style -> style.tooltips(Texts.component("srps.navigation.choose_page")));
        var choices = new UIElement().setId("main-navigation-choices").addClass("path-selector-popup");
        choices.setVisible(false);
        var paths = PathUiSupport.action(player, "srps.navigation.paths", target -> {
            if (energy) PathMenu.open(target);
        }, message);
        paths.setId("main-navigation-paths");
        paths.addClass("main-navigation-tab");
        var configuration = PathUiSupport.action(player, "srps.navigation.energy", target -> {
            if (!energy) ImaginaryEnergyMenu.open(target);
        }, message);
        configuration.setId("main-navigation-energy");
        configuration.addClass("main-navigation-tab");
        (energy ? configuration : paths).addClass("selected-navigation-tab").addClass("primary-action");
        choices.addChildren(paths, configuration);
        navigation.addChildren(toggle, choices);
        if (player.level().isClientSide()) {
            net.luoshu.srps.neoforge.client.ui.PathUiMotion.navigation(toggle, choices);
            PathVisuals.actionIcon(toggle, "navigation", () -> 0);
            PathVisuals.frame(choices, false);
            (energy ? configuration : paths).setOnClick(event -> {
                if (event.button == 0) choices.setVisible(false);
            });
        }
        if (player.level().isClientSide())
            net.luoshu.srps.neoforge.client.ui.MainPageTransition.bind(energy ? paths : configuration, !energy);
        return navigation;
    }
}
