package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import net.luoshu.srps.neoforge.i18n.Texts;

import java.awt.Color;
import java.util.function.IntConsumer;

final class ThemeColorControl extends UIElement {
    private static final String[] CHANNELS = {"hue", "saturation", "brightness"};
    private final float[] hsv = new float[3];
    private final Slider.Horizontal[] sliders = new Slider.Horizontal[3];
    private final Label[] values = new Label[3];
    private final PathColorPicker.RgbField input = new PathColorPicker.RgbField();
    private final ColorSelector picker;
    private final UIElement chip = new UIElement().addClass("theme-current-chip");
    private final UIElement channels = new UIElement().addClass("theme-channels");
    private final Button mode = new Button();
    private int current = -1;
    private boolean wheel;

    ThemeColorControl(String prefix, IntConsumer changed) {
        addClass("theme-color-control");
        input.setId(prefix + "-rgb");
        input.textFieldStyle(s -> s.placeholder(Texts.component("srps.theme_editor.enter_color")));
        input.onColor(rgb -> { showColor(rgb); changed.accept(rgb); });
        picker = PathColorPicker.create(0xFFFFFFFF, argb -> {
            showColor(argb & 0xFFFFFF);
            changed.accept(current);
        });
        picker.setId(prefix + "-picker");
        picker.alphaSlider.setDisplay(false);
        chip.setAllowHitTest(false);
        var top = new UIElement().addClass("theme-color-tools").addChildren(chip, input, mode);
        mode.setId(prefix + "-mode");
        mode.setOnClick(e -> { if (e.button == 0) { wheel = !wheel; showMode(); } });
        for (int i = 0; i < CHANNELS.length; i++) {
            int axis = i;
            int max = max(axis);
            var slider = sliders[i] = new Slider.Horizontal();
            slider.setRange(0, max);
            slider.sliderStyle(s -> s.sliderStep(1f / max));
            slider.addClass("ability-slider").setId(prefix + "-" + CHANNELS[i]);
            slider.setOnValueChanged(value -> {
                hsv[axis] = Math.round(value) / (float) max;
                current = Color.HSBtoRGB(hsv[0], hsv[1], hsv[2]) & 0xFFFFFF;
                sync();
                changed.accept(current);
            });
            values[i] = new Label();
            var name = new Label().setText(Texts.component("srps.theme_editor.channel." + CHANNELS[i]));
            var caption = new UIElement().addClass("theme-slider-caption").addChildren(name, values[i]);
            channels.addChildren(caption, slider);
        }
        addChildren(top, channels, picker);
        showMode();
    }

    boolean valid() { return !input.isError(); }

    void showColor(int rgb) {
        rgb &= 0xFFFFFF;
        if (rgb != current) {
            float[] next = Color.RGBtoHSB(rgb >> 16, (rgb >> 8) & 255, rgb & 255, null);
            if (next[1] > 0) hsv[0] = next[0];
            if (next[2] > 0 || current < 0) hsv[1] = next[1];
            hsv[2] = next[2];
            current = rgb;
        }
        sync();
    }

    private void sync() {
        input.showRgb(current);
        picker.setColor(0xFF000000 | current, false);
        chip.getStyle().backgroundTexture(new ColorRectTexture(0xFF000000 | current));
        for (int i = 0; i < sliders.length; i++) {
            int value = Math.round(hsv[i] * max(i));
            sliders[i].setValue((float)value, false);
            values[i].setText(Texts.component(i == 0 ? "srps.theme_editor.degrees" : "srps.unit.percent", value));
        }
    }

    private void showMode() {
        mode.setText(Texts.component(wheel ? "srps.theme_editor.sliders" : "srps.theme_editor.wheel"));
        picker.setDisplay(wheel);
        channels.setDisplay(!wheel);
    }

    private static int max(int axis) { return axis == 0 ? 360 : 100; }
}
