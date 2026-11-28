package net.luoshu.srps.neoforge.ui.energy;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ColorSelector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Slider;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import net.luoshu.srps.neoforge.system.skill.EnergyReleasePresets;
import net.luoshu.srps.neoforge.ui.common.PresetPanel;
import net.luoshu.srps.neoforge.client.ui.AbilityNodeTooltip;
import net.luoshu.srps.neoforge.client.ui.EnergyReleaseRadar;
import net.luoshu.srps.neoforge.client.ui.EnergyReleaseTrajectory;
import net.luoshu.srps.neoforge.client.ui.EnergyPathBoard;
import net.luoshu.srps.neoforge.client.ui.PathKeyHints;
import net.luoshu.srps.neoforge.client.input.ModKeyMappings;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import net.luoshu.srps.neoforge.system.skill.EnergyFlightPath;
import net.luoshu.srps.neoforge.system.skill.EnergyPathGrid;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings.Axis;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings.Frame;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

final class EnergyReleaseEditor {
    private record Control(Slider slider, Label value) {}
    private final EnumMap<Axis, Control> controls = new EnumMap<>(Axis.class);
    private final EnumMap<Axis, Double> draft = new EnumMap<>(Axis.class);
    final Button relativePosition = new Button();
    final Button beamMode = new Button();
    private boolean curvedBeam;
    private int beamArgb = EnergyReleaseSettings.DEFAULT_BEAM_ARGB;
    private ColorSelector colorPicker;
    private final UIElement colorSwatch = new UIElement();
    private Frame frame = Frame.VIEW;
    private Runnable refreshTrajectory = () -> {};
    private EnergyFlightPath path = EnergyFlightPath.STRAIGHT;
    private EnergyPathBoard activeBoard;
    private boolean ready;
    private EnergyReleaseSettings lastSnapshot;
    private CompoundTag encodedSnapshot;

    UIElement create(UIElement root, Player player, Component[] message, Button save, Button sketch, Label title) {
        var panel = new UIElement().setId("imaginary-energy-content").addClass("energy-config-content");
        var preview = new UIElement().addClass("path-preview").addClass("energy-release-preview");
        var chart = new UIElement().setId("energy-release-chart").addClass("path-preview-view");
        var previewTitle = new Label().setText(Texts.component("srps.energy_config.preview"));
        previewTitle.addClass("path-preview-heading");
        var colors = new UIElement().addClass("energy-color-panel");
        colors.setDisplay(false);
        var colorToggle = new Button().setText(Texts.component("srps.energy_config.beam.color"));
        colorToggle.setId("energy-color-toggle");
        colorToggle.setActive(false);
        colorSwatch.addClass("energy-color-swatch").setAllowHitTest(false);
        var colorActions = new UIElement().addClass("energy-color-actions").addChildren(colorSwatch, colorToggle);
        preview.addChildren(previewTitle, chart, colors, colorActions);
        var flight = new UIElement().addClass("path-preview").addClass("energy-flight-preview");
        var trajectory = new UIElement().setId("energy-release-trajectory").addClass("path-preview-view");
        var legend = new Label();
        legend.addClass("micro");
        var speed = new Label();
        var flightHeading = new UIElement().addClass("energy-flight-heading")
            .addChildren(speed.addClass("path-preview-heading"), legend);
        var diameter = new Label();
        var diameterGauge = new UIElement().addClass("energy-diameter-gauge");
        var distance = new Label();
        var strength = new Label();
        var metrics = new UIElement().addClass("energy-flight-metrics").addChildren(
            metric("srps.energy_config.diameter", diameter).addChild(diameterGauge),
            metric("srps.energy_config.flight_distance", distance).addClass("energy-flight-distance"),
            metric("srps.energy_config.end_strength", strength));
        flight.addChildren(flightHeading, trajectory, metrics);
        var parameters = new UIElement().addClass("path-preview").addClass("energy-release-controls");
        var rows = new ScrollerView();
        rows.addClass("path-info-scroll");
        rows.scrollerStyle(style -> style.mode(ScrollerMode.VERTICAL).verticalScrollDisplay(ScrollDisplay.NEVER)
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
        beamMode.setId("energy-beam-mode").addClass("path-icon-action");
        beamMode.removeChild(beamMode.text);
        beamMode.setActive(false);
        relativePosition.setId("energy-frame-relative").addClass("path-icon-action");
        relativePosition.removeChild(relativePosition.text);
        relativePosition.setDisplay(false);
        sketch.setId("energy-path-open").addClass("path-icon-action");
        sketch.removeChild(sketch.text);
        sketch.style(style -> style.tooltips(Texts.component("srps.energy_path.title"), Texts.component("srps.energy_path.behavior")));
        sketch.setActive(false);
        parameters.addChildren(heading("srps.energy_config.parameters"), rows);
        var sidebar = new UIElement().addClass("energy-release-sidebar").addChildren(flight, parameters);
        panel.addChildren(preview, sidebar);
        load(EnergyReleaseSettings.DEFAULT);

        var snapshot = new BindableValue<Tag>(new CompoundTag());
        snapshot.setDisplay(false);
        snapshot.bind(DataBindingBuilder.tagS2C(() -> snapshot(player))
            .onRemoteSyncReceived(tag -> {
                if (tag instanceof CompoundTag data) EnergyReleaseSettings.decode(data).result().ifPresent(settings -> {
                    ready = true;
                    load(settings);
                    controls.values().forEach(control -> control.slider().setActive(true));
                    save.setActive(true);
                    beamMode.setActive(true);
                    colorToggle.setActive(true);
                    sketch.setActive(true);
                });
            }).build());
        panel.addChild(snapshot);

        panel.onMessage("energy_release.save", tag -> {
            if (!(player instanceof ServerPlayer server) || !server.isAlive() || server.isSpectator()) return;
            try {
                server.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, validatedDraft(server, tag));
                message[0] = Texts.component("srps.energy_config.saved");
            } catch (IllegalArgumentException invalid) {
                message[0] = Texts.message(invalid);
            }
        });
        if (player.level().isClientSide()) {
            colorToggle.setOnClick(event -> {
                if (!ready || event.button != 0) return;
                if (colorPicker == null) {
                    colorPicker = new ColorSelector();
                    colorPicker.setId("energy-beam-color").addClass("energy-color-picker");
                    colorPicker.removeChild(colorPicker.textContainer);
                    colorPicker.hsbButton.setDisplay(false);
                    colorPicker.pickerContainer.layout(layout -> layout.heightPercent(100));
                    colorPicker.setColor(beamArgb, false).setOnColorChangeListener(this::updateColor);
                    colors.addChildren(colorPicker, new Label().setText(Texts.component("srps.energy_config.beam.color_help")).addClass("micro"));
                }
                boolean open = chart.isDisplayed();
                chart.setDisplay(!open);
                colors.setDisplay(open);
                previewTitle.setText(Texts.component(open ? "srps.energy_config.beam.color" : "srps.energy_config.preview"));
                colorToggle.setText(Texts.component(open ? "srps.energy_config.preview" : "srps.energy_config.beam.color"));
            });
            rows.viewPort.style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
            PathVisuals.frame(preview, false);
            PathVisuals.frame(flight, false);
            PathVisuals.frame(parameters, false);
            AbilityNodeTooltip.install(root, element -> {
                if (element == beamMode) return new AbilityNodeTooltip.Content(
                    curvedBeam ? "srps.energy_config.beam.curved" : "srps.energy_config.beam.straight",
                    "srps.energy_config.beam.description", List.of(), List.of(), List.of());
                if (element == relativePosition) return new AbilityNodeTooltip.Content(frame.label(),
                    "srps.energy_config.frame.description", List.of(), List.of(), List.of());
                var axis = axesByRow.get(element);
                return axis == null ? null
                    : new AbilityNodeTooltip.Content(axis.label(), axis.label() + ".description", List.of(), List.of(), List.of());
            });
            save.setOnClick(event -> {
                if (event.button != 0 || !ready) return;
                var settings = settings();
                if (settings.valid()) panel.sendMessage("energy_release.save", settings.encode());
            });
            PathVisuals.actionIcon(relativePosition, "launch_frame", () -> frame == Frame.RELATIVE ? 1 : 0);
            PathVisuals.actionIcon(beamMode, "beam_mode", () -> curvedBeam ? 1 : 0);
            beamMode.setOnClick(event -> {
                if (event.button == 0 && ready) curvedBeam = !curvedBeam;
            });
            relativePosition.setOnClick(event -> {
                if (event.button == 0) frame = frame == Frame.VIEW ? Frame.RELATIVE : Frame.VIEW;
            });
            EnergyReleaseRadar.install(chart, draft::get, this::edit);
            var plot = new EnergyReleaseTrajectory(trajectory, diameterGauge);
            PathVisuals.actionIcon(sketch, "trajectory", () -> 0);
            sketch.setOnClick(event -> {
                if (event.button != 0 || !ready) return;
                preview.setDisplay(false);
                sidebar.setDisplay(false);
                sketch.setDisplay(false);
                beamMode.setDisplay(false);
                relativePosition.setDisplay(true);
                title.setText(Texts.component("srps.energy_path.title"));
                var board = new EnergyPathBoard(path, () -> frame);
                activeBoard = board;
                panel.addChild(board.create(() -> {
                    path = board.draftPath();
                    activeBoard = null;
                    panel.removeChild(board);
                    preview.setDisplay(true);
                    sidebar.setDisplay(true);
                    sketch.setDisplay(true);
                    beamMode.setDisplay(true);
                    relativePosition.setDisplay(false);
                    title.setText(Texts.component("srps.energy_config.title"));
                    refreshTrajectory.run();
                }));
            });
            refreshTrajectory = () -> {
                var settings = settings();
                double reach = plot.update(settings);
                legend.setText(Texts.component(path.points().isEmpty() ? "srps.energy_config.gravity_guide" : "srps.energy_path.preview"));
                speed.setText(Texts.component("srps.energy_config.launch_speed", format(settings.speed())));
                diameter.setText(Texts.component("srps.unit.blocks", format(settings.radius() * 2)));
                distance.setText(Texts.component("srps.unit.blocks", format(reach)));
                strength.setText(Component.literal(format(settings.strength())));
            };
            refreshTrajectory.run();
        }
        return panel;
    }

    UIElement presets(UIElement root, Player player, Component[] message) {
        var panel = PresetPanel.create(player, message, root, Texts.component("srps.energy_config.title"),
            EnergyReleasePresets.LIMIT, "srps.energy_preset.replace_warning", new PresetPanel.Library() {
                public List<String> names() {
                    return player.getData(SrpsPathData.ENERGY_RELEASE_PRESETS).entries().stream().map(EnergyReleasePresets.Entry::name).toList();
                }
                public boolean addDraft(CompoundTag request) {
                    if (!ready) return false;
                    request.put("draft", settings().encode());
                    return true;
                }
                public String save(ServerPlayer server, String name, CompoundTag request) {
                    return EnergyReleasePresets.store(server, name, validatedDraft(server, request.getCompound("draft")));
                }
                public String importCode(ServerPlayer server, String name, String code) {
                    var entry = EnergyReleasePresets.Entry.readShare(code);
                    return EnergyReleasePresets.store(server, name.isBlank() ? entry.name() : name, entry.settings());
                }
                public String share(ServerPlayer server, String name) {
                    return server.getData(SrpsPathData.ENERGY_RELEASE_PRESETS).get(name).share();
                }
                public void delete(ServerPlayer server, String name) { EnergyReleasePresets.delete(server, name); }
                public PresetPanel.Apply prepare(ServerPlayer server, String name, CompoundTag response) {
                    var target = server.getData(SrpsPathData.ENERGY_RELEASE_PRESETS).get(name);
                    return (backup, request, result) -> {
                        var copy = EnergyReleasePresets.apply(server, target, backup
                            ? Optional.of(validatedDraft(server, request.getCompound("draft"))) : Optional.empty());
                        result.put("applied", target.settings().encode());
                        return copy;
                    };
                }
                public void receive(CompoundTag response) {
                    if (response.contains("applied")) EnergyReleaseSettings.decode(response.getCompound("applied")).result()
                        .ifPresent(EnergyReleaseEditor.this::load);
                }
            });
        if (player.level().isClientSide()) {
            panel.select("#ability-preset-more").forEach(button -> button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                var shortcut = Texts.component("srps.energy_preset.shortcut",
                    PathKeyHints.tooltipKey(ModKeyMappings.IMAGINARY_ENERGY_RELEASE.getTranslatedKeyMessage()),
                    PathKeyHints.tooltipKey(Texts.component("srps.key_hint.alt")));
                event.hoverTooltips = HoverTooltips.empty().append(Texts.component("srps.path_ability_preset_u_i.text_22"), shortcut);
            }));
        }
        return panel;
    }

    private static EnergyReleaseSettings validatedDraft(ServerPlayer server, CompoundTag tag) {
        var settings = EnergyReleaseSettings.decode(tag).result().orElseThrow(() -> Texts.error("srps.energy_config.invalid"));
        if (!settings.path().equals(server.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS).path())
            && !new EnergyPathGrid().appendPath(settings.path())) throw Texts.error("srps.energy_config.invalid_path");
        return settings;
    }

    private static UIElement heading(String key) {
        return new Label().setText(Texts.component(key)).addClass("path-preview-heading");
    }

    private static UIElement metric(String key, Label value) {
        return new UIElement().addClass("energy-flight-metric").addChildren(
            new Label().setText(Texts.component(key)).addClass("micro"), value.addClass("path-preview-heading"));
    }

    private CompoundTag snapshot(Player player) {
        var current = player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS);
        if (current != lastSnapshot) {
            encodedSnapshot = current.encode();
            lastSnapshot = current;
        }
        return encodedSnapshot;
    }

    private EnergyReleaseSettings settings() {
        return new EnergyReleaseSettings(draft.get(Axis.ENERGY), draft.get(Axis.STRENGTH),
            draft.get(Axis.FREQUENCY), draft.get(Axis.RADIUS), draft.get(Axis.SPEED), activeBoard == null ? path : activeBoard.draftPath(),
            frame, curvedBeam, beamArgb);
    }

    private void updateColor(int argb) {
        beamArgb = argb;
        colorSwatch.style(style -> style.backgroundTexture(new ColorRectTexture(argb)));
    }

    private void load(EnergyReleaseSettings settings) {
        path = settings.path();
        frame = settings.frame();
        curvedBeam = settings.curvedBeam();
        updateColor(settings.beamArgb());
        if (colorPicker != null) colorPicker.setColor(beamArgb, false);
        for (var axis : Axis.values()) setValue(axis, settings.value(axis));
        if (activeBoard != null) activeBoard.load(path);
        else refreshTrajectory.run();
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
