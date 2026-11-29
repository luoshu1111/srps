package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.elements.ColorSelector;
import java.util.Locale;
import java.util.function.IntConsumer;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.luoshu.srps.neoforge.ui.theme.PathThemeColors;

public final class PathColorPicker {
    private PathColorPicker() {}

    static final class RgbField extends TextField {
        RgbField() {
            addClass("conversion-input");
            setAnyString();
            setTextValidator(value -> PathThemeColors.parseColor(value.strip()).isSuccess());
        }

        void onColor(IntConsumer changed) {
            setTextResponder(value -> PathThemeColors.parseColor(value.strip()).ifSuccess(changed::accept));
        }

        void showRgb(int color) {
            if (PathThemeColors.parseColor(getRawText().strip()).result().orElse(-1) != (color & 0xFFFFFF)) {
                setText(String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF), false);
                onRawTextUpdate();
            }
        }
    }

    public static ColorSelector create(int argb, IntConsumer changed) {
        var picker = new ColorSelector();
        picker.addClass("path-color-picker");
        picker.removeChild(picker.textContainer);
        picker.hsbButton.setDisplay(false);
        picker.pickerContainer.layout(layout -> layout.heightPercent(100));
        return picker.setColor(argb, false).setOnColorChangeListener(changed);
    }
}
