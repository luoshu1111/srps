package net.luoshu.srps.neoforge.ui.energy;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Slider;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import net.luoshu.srps.neoforge.client.ui.AbilityNodeTooltip;
import net.luoshu.srps.neoforge.client.ui.EnergyReleaseRadar;
import net.luoshu.srps.neoforge.client.ui.EnergyReleaseTrajectory;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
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
    private record Control(Slider slider, Label value) {}
    private final EnumMap<Axis, Control> controls = new EnumMap<>(Axis.class);
    private final EnumMap<Axis, Double> draft = new EnumMap<>(Axis.class);
    private Runnable refreshTrajectory = () -> {};
    private boolean ready;

    UIElement create(UIElement root, Player player, Component[] message, Button save) {
        var panel = new UIElement().setId("imaginary-energy-content").addClass("energy-config-content");
        var preview = new UIElement().addClass("path-preview").addClass("energy-release-preview");
        var chart = new UIElement().setId("energy-release-chart").addClass("path-preview-view");
        preview.addChildren(heading("srps.energy_config.preview"), chart);
        var flight = new UIElement().addClass("path-preview").addClass("energy-flight-preview");
        var trajectory = new UIElement().setId("energy-release-trajectory").addClass("path-preview-view");
        var legend = new Label().setText(Texts.component("srps.energy_config.gravity_guide")).addClass("micro");
        var speed = new Label();
        var flightHeading = new UIElement().addClass("energy-flight-heading")
            .addChildren(speed.addClass("path-preview-heading"), legend);
        var diameter = new Label();
        var distance = new Label();
        var strength = new Label();
        var metrics = new UIElement().addClass("energy-flight-metrics").addChildren(
            metric("srps.energy_config.diameter", diameter),
            metric("srps.energy_config.flight_distance", distance).addClass("energy-flight-distance"),
            metric("srps.energy_config.end_strength", strength));
        flight.addChildren(flightHeading, trajectory, metrics);
        var parameters = new UIElement().addClass("path-preview").addClass("energy-release-controls");
        var rows = new ScrollerView();
        rows.addClass("path-info-scroll");
        rows.scrollerStyle(style -> style.mode(ScrollerMode.VERTICAL).verticalScrollDisplay(ScrollDisplay.AUTO)
            .horizontalScrollDisplay(ScrollDisplay.NEVER).scrollerViewStyle(3));
        rows.viewContainer.addClass("energy-release-rows").addClass("tooltip-icon-list");
        rows.viewPort.layout(layout -> layout.paddingAll(0));
        var axesByRow = new IdentityHashMap<UIElement, Axis>();
        for (var axis : Axis.values()) {
            var row = new UIElement().addClass("energy-release-row");
            axesByRow.put(row, axis);
            var label = new Label().setText(Texts.component(axis.label())).addClass("muted");
            var value = new Label();
            value.addClass("path-preview-heading");
            var slider = new Slider.Horizontal();
            slider.setId("energy-release-" + axis.id);
            slider.addClass("ability-slider");
            slider.setRange((float) axis.min, (float) axis.max);
            double step = axis == Axis.FREQUENCY ? 1 : 0.01;
            slider.sliderStyle(style -> style.sliderStep((float) (step / (axis.max - axis.min))));
            slider.setOnValueChanged(number -> edit(axis, number));
            slider.addEventListener(UIEvents.MOUSE_WHEEL, UIEvent::stopPropagation);
            slider.setActive(false);
            controls.put(axis, new Control(slider, value));
            row.addChildren(label, slider, value);
            rows.addScrollViewChild(row);
        }
        save.setId("energy-release-save");
        save.setText(Texts.component("srps.energy_config.save"));
        save.addClass("primary-action");
        save.setActive(false);
        parameters.addChildren(heading("srps.energy_config.parameters"), rows);
        var sidebar = new UIElement().addClass("energy-release-sidebar").addChildren(flight, parameters);
        panel.addChildren(preview, sidebar);
        load(EnergyReleaseSettings.DEFAULT);

        var snapshot = new BindableValue<Tag>(new CompoundTag());
        snapshot.setDisplay(false);
        snapshot.bind(DataBindingBuilder.tagS2C(() -> player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS).encode())
            .onRemoteSyncReceived(tag -> {
                if (tag instanceof CompoundTag data) EnergyReleaseSettings.decode(data).result().ifPresent(settings -> {
                    ready = true;
                    load(settings);
                    controls.values().forEach(control -> control.slider().setActive(true));
                    save.setActive(true);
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
            rows.viewPort.style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
            PathVisuals.frame(preview, false);
            PathVisuals.frame(flight, false);
            PathVisuals.frame(parameters, false);
            AbilityNodeTooltip.install(root, element -> {
                var axis = axesByRow.get(element);
                return axis == null ? null
                    : new AbilityNodeTooltip.Content(axis.label(), axis.label() + ".description", List.of(), List.of(), List.of());
            });
            save.setOnClick(event -> {
                if (event.button != 0 || !ready) return;
                var settings = settings();
                if (settings.valid()) panel.sendMessage("energy_release.save", settings.encode());
            });
            EnergyReleaseRadar.install(chart, draft::get, this::edit);
            var plot = new EnergyReleaseTrajectory(trajectory);
            refreshTrajectory = () -> {
                var settings = settings();
                double reach = plot.update(settings);
                speed.setText(Texts.component("srps.energy_config.launch_speed", format(settings.speed())));
                diameter.setText(Texts.component("srps.unit.blocks", format(settings.radius() * 2)));
                distance.setText(Texts.component("srps.unit.blocks", format(reach)));
                strength.setText(Component.literal(format(settings.strength())));
            };
            refreshTrajectory.run();
        }
        return panel;
    }

    private static UIElement heading(String key) {
        return new Label().setText(Texts.component(key)).addClass("path-preview-heading");
    }

    private static UIElement metric(String key, Label value) {
        return new UIElement().addClass("energy-flight-metric").addChildren(
            new Label().setText(Texts.component(key)).addClass("micro"), value.addClass("path-preview-heading"));
    }

    private EnergyReleaseSettings settings() {
        return new EnergyReleaseSettings(draft.get(Axis.ENERGY), draft.get(Axis.STRENGTH),
            draft.get(Axis.FREQUENCY), draft.get(Axis.RADIUS), draft.get(Axis.SPEED));
    }

    private void load(EnergyReleaseSettings settings) {
        for (var axis : Axis.values()) setValue(axis, settings.value(axis));
        refreshTrajectory.run();
    }

    private void edit(Axis axis, double value) {
        if (!ready) return;
        value = Math.clamp(value, axis.min, axis.max);
        value = axis == Axis.FREQUENCY ? Math.round(value) : Math.round(value * 100) / 100.0;
        if (axis == Axis.ENERGY && value <= draft.get(Axis.STRENGTH))
            value = (Math.round(draft.get(Axis.STRENGTH) * 100) + 1) / 100.0;
        if (axis == Axis.STRENGTH && value >= draft.get(Axis.ENERGY))
            value = (Math.round(draft.get(Axis.ENERGY) * 100) - 1) / 100.0;
        setValue(axis, value);
        refreshTrajectory.run();
    }

    private void setValue(Axis axis, double value) {
        draft.put(axis, value);
        var control = controls.get(axis);
        control.slider().setValue((float) value, false);
        control.value().setText(axis == Axis.FREQUENCY
            ? Texts.component("srps.unit.percent", Math.round(value * 100 / axis.max))
            : Component.literal(format(value)));
    }

    private static String format(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
