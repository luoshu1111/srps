package net.luoshu.srps.neoforge.ui.energy;

import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.common.MainPageNavigation;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class ImaginaryEnergyMenu {
    public static final ResourceLocation ID = ResourceLocation.parse("srps:imaginary_energy_config");

    private ImaginaryEnergyMenu() {}

    public static void register() {
        PlayerUIMenuType.register(ID, player -> ImaginaryEnergyMenu::create);
    }

    public static void open(ServerPlayer player) { PathUiSupport.open(player, ID); }

    public static ModularUI create(Player player) {
        var root = new UIElement().setId("imaginary-energy-shell");
        Component[] message = {Component.empty()};
        root.addChild(new UIElement().addClass("page-heading-row").addChild(
            new Label().setText(Texts.component("srps.energy_config.title")).addClass("page-heading")));
        root.addChild(new UIElement().setId("imaginary-energy-content").addClass("energy-config-content"));
        var status = new Label();
        status.addClass("menu-status");
        status.bind(DataBindingBuilder.componentS2C(() -> message[0]).build());
        root.addChild(status);
        return PathUiSupport.finish(root, player, MainPageNavigation.create(player, true, message));
    }
}
