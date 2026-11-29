package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.ability.EditorIcon;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.minecraft.network.chat.Component;
import java.math.BigDecimal;
import java.util.*;

final class ThemeOpacityControls extends UIElement {
    private static final int PAGE_SIZE = 5;
    private final ThemeEditorData data;
    private final TextField search = new TextField();
    private final UIElement rows = new UIElement().addClass("theme-opacity-rows");
    private final Button prev = new Button(), next = new Button();
    private final Label count = new Label();
    private final List<TextField> inputs = new ArrayList<>();
    private int page;

    ThemeOpacityControls(ThemeEditorData data) {
        this.data = data;
        addClass("theme-opacity-page");
        search.setId("theme-opacity-search").addClass("conversion-input");
        search.setAnyString();
        search.textFieldStyle(s -> s.placeholder(Texts.component("srps.theme_editor.search")));
        search.setTextResponder(ignored -> { if (valid()) list(0); });
        prev.setText(Component.literal("‹"));
        next.setText(Component.literal("›"));
        prev.setOnClick(e -> { if (e.button == 0 && valid()) list(page - 1); });
        next.setOnClick(e -> { if (e.button == 0 && valid()) list(page + 1); });
        addChildren(new UIElement().addClass("theme-opacity-nav").addChildren(search, prev, count, next), rows);
    }

    boolean valid() { return inputs.stream().allMatch(field -> validPercent(field.getRawText())); }

    void open() { list(page); }

    private void list(int requested) {
        var keys = new LinkedHashSet<>(List.of("page_background", "panel", "path_tooltip_background", "tooltip_background", "tooltip_header", "tooltip_section"));
        keys.addAll(ThemeEditorRoles.SURFACES);
        keys.addAll(data.opacity.keySet());
        String query = search.getText().strip();
        String folded = query.toLowerCase(Locale.ROOT);
        var matches = new ArrayList<String>();
        for (String key : keys) {
            if (key.toLowerCase(Locale.ROOT).contains(folded) || label(key).getString().toLowerCase(Locale.ROOT).contains(folded)) matches.add(key);
        }
        if (!query.isEmpty() && matches.isEmpty()) matches.add(query);
        else if (!query.isEmpty() && !keys.contains(query) && query.matches("[a-z0-9_.:-]+")) matches.add(query);
        int pages = Math.max(1, Math.ceilDiv(matches.size(), PAGE_SIZE));
        page = Math.clamp(requested, 0, pages - 1);
        prev.setActive(page > 0);
        next.setActive(page + 1 < pages);
        count.setText(Texts.component("srps.theme_editor.page_count", page + 1, pages));
        rows.clearAllChildren();
        inputs.clear();
        matches.stream().skip((long) page * PAGE_SIZE).limit(PAGE_SIZE).forEach(this::row);
        PathUiSupport.decorateButtons(rows);
    }

    private static Component label(String key) {
        return key.equals("tooltip_background") ? Texts.component("srps.theme_editor.role.item_tooltip_background") : ThemeEditorRoles.label(key);
    }

    private void row(String key) {
        float fallback = switch (key) {
            case "page_background" -> 245 / 255f;
            case "tooltip_background" -> 198 / 255f;
            default -> 1;
        };
        float value = data.opacity.getOrDefault(key, fallback);
        var name = new Label().setText(label(key)).addClass("theme-opacity-name");
        var slider = new Slider.Horizontal();
        slider.setId("theme-opacity-" + key).addClass("ability-slider");
        slider.setRange(0, 100);
        slider.sliderStyle(style -> style.sliderStep(.01f));
        slider.setValue(value * 100, false);
        var number = new TextField();
        number.setId("theme-percent-" + key).addClass("conversion-input");
        number.setAnyString();
        number.setTextValidator(ThemeOpacityControls::validPercent);
        number.setText(data.opacity.containsKey(key) ? new BigDecimal(Float.toString(value)).movePointRight(2).stripTrailingZeros().toPlainString()
            : String.format(Locale.ROOT, "%.1f", value * 100).replaceFirst("\\.0$", ""), false);
        inputs.add(number);
        var reset = EditorIcon.CLEAR.button("srps.theme_editor.reset");
        reset.setId("theme-reset-" + key);
        reset.setOnClick(e -> {
            if (e.button == 0) { data.opacity.remove(key); list(page); }
        });
        slider.setOnValueChanged(v -> {
            int percent = Math.round(v);
            data.opacity.put(key, percent / 100f);
            slider.setValue((float)percent, false);
            number.setText(Integer.toString(percent), false);
        });
        number.setTextResponder(text -> {
            if (!validPercent(text)) return;
            float fraction = Float.parseFloat(text.strip()) / 100f;
            data.opacity.put(key, fraction);
            slider.setValue(fraction * 100, false);
        });
        rows.addChild(new UIElement().addClass("theme-opacity-row").addChildren(name, slider, number,
            new Label().setText(Texts.component("srps.theme_editor.percent_sign")), reset));
    }

    private static boolean validPercent(String raw) {
        try {
            float value = Float.parseFloat(raw.strip());
            return value >= 0 && value <= 100;
        } catch (NumberFormatException ignored) { return false; }
    }
}
