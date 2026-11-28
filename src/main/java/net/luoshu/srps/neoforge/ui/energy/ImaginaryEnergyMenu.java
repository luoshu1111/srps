package net.luoshu.srps.neoforge.ui.energy;

import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.common.*;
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
        var title = new Label();
        title.setText(Texts.component("srps.energy_config.title"));
        root.addChild(new UIElement().addClass("page-heading-row").addChild(title.addClass("page-heading")));
        var save = new Button();
        var sketch = new Button();
        var editor = new EnergyReleaseEditor();
        root.addChild(editor.create(root, player, message, save, sketch, title));
        var status = new Label();
        status.addClass("menu-status");
        status.bind(DataBindingBuilder.componentS2C(() -> message[0]).build());
        root.addChild(new UIElement().addClass("energy-config-footer").addClass("tooltip-icon-list")
            .addChildren(status, editor.presets(root, player, message), editor.beamMode, sketch, editor.relativePosition, save));
        return PathUiSupport.finish(root, player, MainPageNavigation.create(player, true, message));
    }
}
