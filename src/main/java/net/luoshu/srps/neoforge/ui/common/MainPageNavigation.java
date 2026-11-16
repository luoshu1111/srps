package net.luoshu.srps.neoforge.ui.common;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import net.luoshu.srps.neoforge.ui.energy.ImaginaryEnergyMenu;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

public final class MainPageNavigation {
    public static final int WIDTH = 22;

    private MainPageNavigation() {}

    public static UIElement create(Player player, boolean energy, Component[] message) {
        var navigation = new UIElement().setId("main-page-navigation");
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
        (energy ? configuration : paths).addClass("selected-navigation-tab");
        navigation.addChildren(paths, configuration);
        if (player.level().isClientSide())
            net.luoshu.srps.neoforge.client.ui.MainPageTransition.bind(energy ? paths : configuration, !energy);
        return navigation;
    }
}
