package net.luoshu.srps.neoforge.ui.energy;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import net.luoshu.srps.neoforge.client.ui.AbilityNodeTooltip;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings.Axis;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

final class EnergyReleaseEditor {
    private final EnumMap<Axis, TextField> fields = new EnumMap<>(Axis.class);
    private final Label feedback = new Label();
    private final Button save = new Button();
    private EnergyReleaseSettings preview = EnergyReleaseSettings.DEFAULT;
    private boolean ready;

    UIElement create(UIElement root, Player player, Component[] message) {
        var panel = new UIElement().setId("imaginary-energy-content").addClass("energy-config-content");
        var chart = new UIElement().setId("energy-release-chart").addClass("energy-release-chart");
        var controls = new UIElement().addClass("energy-release-controls");
        var axesByRow = new IdentityHashMap<UIElement, Axis>();
        for (var axis : Axis.values()) {
            var row = new UIElement().addClass("energy-release-row");
            axesByRow.put(row, axis);
            var label = new Label().setText(Texts.component(axis.label()));
            var field = new TextField();
            field.setId("energy-release-" + axis.id);
            field.addClass("energy-release-value");
            field.setAnyString();
            fields.put(axis, field);
            row.addChildren(label, field);
            controls.addChild(row);
        }
        save.setId("energy-release-save");
        save.setText(Texts.component("srps.energy_config.save"));
        save.addClass("primary-action");
        feedback.addClass("preset-hint");
        controls.addChildren(save, feedback);
        panel.addChildren(chart, controls);
        setFields(EnergyReleaseSettings.DEFAULT);

        var snapshot = new BindableValue<Tag>(new CompoundTag());
        snapshot.setDisplay(false);
        snapshot.bind(DataBindingBuilder.tagS2C(() -> player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS).encode())
            .onRemoteSyncReceived(tag -> {
                if (tag instanceof CompoundTag data) EnergyReleaseSettings.decode(data).result().ifPresent(settings -> {
                    ready = true;
                    setFields(settings);
                });
            }).build());
        panel.addChild(snapshot);

        panel.onMessage("energy_release.save", tag -> {
            if (!(player instanceof ServerPlayer server) || !server.isAlive() || server.isSpectator()) return;
            var settings = EnergyReleaseSettings.decode(tag).result();
            if (settings.isEmpty()) {
                message[0] = Texts.component("srps.energy_config.invalid");
                return;
            }
            server.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, settings.get());
            message[0] = Texts.component("srps.energy_config.saved");
        });
        if (player.level().isClientSide()) {
            AbilityNodeTooltip.install(root, element -> {
                var axis = axesByRow.get(element);
                return axis == null ? null
                    : new AbilityNodeTooltip.Content(axis.label(), axis.label() + ".description", List.of(), List.of(), List.of());
            });
            save.setOnClick(event -> {
                var settings = readFields();
                if (event.button == 0 && ready && settings != null && settings.valid())
                    panel.sendMessage("energy_release.save", settings.encode());
            });
            fields.values().forEach(field -> field.registerValueListener(value -> refresh()));
            net.luoshu.srps.neoforge.client.ui.EnergyReleaseRadar.install(chart, axis -> preview.value(axis),
                (axis, value) -> {
                    if (!ready) return;
                    if (axis == Axis.ENERGY) value = Math.max(value, Math.floor(preview.strength() * 100 + 1e-8) / 100 + 0.01);
                    if (axis == Axis.STRENGTH) value = Math.min(value, Math.ceil(preview.energy() * 100 - 1e-8) / 100 - 0.01);
                    var settings = readFields();
                    if (settings == null || !settings.valid()) setFields(preview);
                    fields.get(axis).setText(format(Math.round(value * 100) / 100.0));
                    refresh();
                });
            refresh();
        }
        return panel;
    }

    private void setFields(EnergyReleaseSettings settings) {
        for (var axis : Axis.values()) fields.get(axis).setText(format(settings.value(axis)));
        refresh();
    }

    private void refresh() {
        var settings = readFields();
        boolean valid = settings != null && settings.valid();
        if (valid) preview = settings;
        save.setActive(ready && valid);
        feedback.setText(valid ? Component.empty() : Texts.component("srps.energy_config.invalid"));
    }

    private EnergyReleaseSettings readFields() {
        try {
            return new EnergyReleaseSettings(number(Axis.ENERGY), number(Axis.STRENGTH), number(Axis.FREQUENCY),
                number(Axis.RADIUS), number(Axis.SPEED));
        } catch (NumberFormatException exception) { return null; }
    }

    private double number(Axis axis) {
        return Double.parseDouble(fields.get(axis).getValue().trim());
    }

    private static String format(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
