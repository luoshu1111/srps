package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import net.luoshu.srps.neoforge.client.ui.ThemeEditorRoles.Section;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.common.PathSelector;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.luoshu.srps.neoforge.ui.theme.PathThemeColors;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.*;

final class ThemeEditorOptions extends UIElement {
    private static final int PAGE_SIZE = 4;
    private final ThemeEditorData data;
    private final Supplier<PathThemeColors.Palette> palette;
    private final BiConsumer<String, Consumer<Path>> chooseFile;
    private final PathSelector<Section> sections = new PathSelector<>();
    private final Button backToIcons = new Button();
    private final UIElement nav = new UIElement().addClass("theme-editor-row");
    private final TextField search = new TextField();
    private final UIElement rows = new UIElement().addClass("theme-editor-list");
    private final UIElement browser = new UIElement().addClass("theme-editor-fields");
    private final UIElement detail = new UIElement().addClass("theme-editor-palette");
    private final Button prev = new Button(), next = new Button();
    private final Label pageNumber = new Label();
    private final Minecraft client = Minecraft.getInstance();
    private final LinkedHashSet<String> matches = new LinkedHashSet<>();
    private final ThemeEditorRoles roles = new ThemeEditorRoles();
    private Section section = Section.GENERAL;
    private String selected;
    private int page;
    private boolean changing;
    private BooleanSupplier pending = () -> true;
    private final ThemeImagePreview preview;

    ThemeEditorOptions(ThemeEditorData data, ThemeImagePreview preview, Supplier<PathThemeColors.Palette> palette, BiConsumer<String, Consumer<Path>> chooseFile, Runnable returnToIcons) {
        this.data = data;
        this.preview = preview;
        this.palette = palette;
        this.chooseFile = chooseFile;
        addClass("theme-editor-body");
        sections.setId("theme-editor-section");
        sections.setCandidateUIProvider(value -> new Label().setText(value == null ? Component.empty() : value.label()).addClass("path-selector-option"));
        sections.selectorStyle(style -> style.maxItemCount(Section.values().length));
        backToIcons.setText(Texts.component("srps.theme_editor.back_bulk")).setId("theme-editor-back-bulk");
        backToIcons.setOnClick(e -> { if (e.button == 0 && commit()) returnToIcons.run(); });
        sections.setOnValueChanged(value -> {
            if (!commit()) { sections.setSelected(section, false); return; }
            section = value;
            restart();
        });
        search.setAnyString();
        search.setId("theme-editor-search").addClass("conversion-input");
        search.textFieldStyle(s -> s.placeholder(Texts.component("srps.theme_editor.search")));
        search.setTextResponder(ignored -> { if (!changing) list(0); });
        prev.setText(Component.literal("‹")).setId("theme-editor-prev");
        next.setText(Component.literal("›")).setId("theme-editor-next");
        prev.setOnClick(e -> { if (e.button == 0) list(page - 1); });
        next.setOnClick(e -> { if (e.button == 0) list(page + 1); });
        nav.addChildren(prev, pageNumber, next);
        browser.addChildren(backToIcons, sections, search, rows, nav);
        addChildren(browser, detail);
    }

    void browse(Section first, Section... remaining) {
        var choices = new ArrayList<Section>();
        choices.add(first);
        choices.addAll(List.of(remaining));
        section = first;
        sections.setCandidates(choices);
        sections.setSelected(section, false);
        sections.setDisplay(choices.size() > 1);
        backToIcons.setDisplay(first == Section.ICONS);
        restart();
    }

    private void restart() {
        changing = true;
        search.setText("");
        changing = false;
        selected = null;
        list(0);
        if (selected == null && !matches.isEmpty()) selected = matches.getFirst();
        showDetail();
        markRows();
    }

    private void list(int requestedPage) {
        var keys = roles.keys(section, data, palette);
        String query = search.getText().strip();
        String folded = query.toLowerCase(Locale.ROOT);
        boolean resourceKey = section == Section.ICONS || section == Section.FILES;
        matches.clear();
        for (String key : keys) {
            if (key.toLowerCase(Locale.ROOT).contains(folded) || roles.label(section, key).getString().toLowerCase(Locale.ROOT).contains(folded)) matches.add(key);
        }
        if (!query.isEmpty() && section != Section.GENERAL && !keys.contains(query)
            && (section != Section.LANGUAGES || query.matches("[a-z0-9_-]+"))
            && (!resourceKey || ThemeEditorData.safeAssetId(ResourceLocation.tryParse(query)) && query.contains(":"))) {
            matches.add(resourceKey ? ResourceLocation.parse(query).toString() : query);
        }
        int pages = Math.max(1, Math.ceilDiv(matches.size(), PAGE_SIZE));
        page = Math.clamp(requestedPage, 0, pages - 1);
        nav.setDisplay(pages > 1);
        prev.setActive(page > 0);
        next.setActive(page + 1 < pages);
        pageNumber.setText(Texts.component("srps.theme_editor.page_count", page + 1, pages));
        rows.clearAllChildren();
        matches.stream().skip((long) page * PAGE_SIZE).limit(PAGE_SIZE).forEach(key -> {
            var b = new Button().setText(keys.contains(key) ? roles.label(section, key) : Texts.component("srps.theme_editor.add_key", Component.literal(key)));
            b.setId("theme-role-" + key);
            b.style(style -> style.tooltips(Component.literal(key)));
            if (section == Section.ICONS) {
                var thumb = new UIElement().addClass("theme-icon-thumb");
                thumb.setAllowHitTest(false);
                thumb.getStyle().backgroundTexture(SpriteTexture.of(ResourceLocation.parse(key)));
                b.addChild(thumb);
                b.addClass("theme-icon-choice");
            }
            b.setOnClick(e -> {
                if (e.button != 0 || !commit()) return;
                selected = key;
                showDetail();
                markRows();
            });
            rows.addChild(b);
        });
        markRows();
        PathUiSupport.decorateButtons(rows);
    }

    private void markRows() {
        for (var row : rows.getChildren()) {
            if (row.getId().equals("theme-role-" + selected)) row.addClass("selected-info-tab");
            else row.removeClass("selected-info-tab");
        }
    }

    boolean commit() { return pending.getAsBoolean(); }

    private void showDetail() {
        preview.clear();
        pending = () -> true;
        detail.clearAllChildren();
        if (selected == null) {
            detail.addChild(new Label().setText(Texts.component("srps.theme_editor.enter_asset")));
            return;
        }
        String key = selected;
        detail.addChild(new Label().setText(roles.label(section, key)));
        switch (section) {
            case GENERAL -> general(key);
            case LANGUAGES -> translation(key);
            case COLORS -> color(key);
            case PATTERNS -> toggle(data.inverted.contains(key), on -> { if (on) data.inverted.add(key); else data.inverted.remove(key); });
            case IMAGES -> asset(data.images.get(key), false, v -> put(data.images, key, v));
            case ICONS -> {
                var id = ResourceLocation.parse(key);
                asset(data.icons.get(id), false, v -> put(data.icons, id, v));
            }
            case FILES -> {
                var id = ResourceLocation.parse(key);
                local(data.files.get(id), null, path -> put(data.files, id, path));
            }
        }
        PathUiSupport.decorateButtons(detail);
    }

    private void general(String key) {
        switch (key) {
            case "background_image" -> asset(data.background, false, v -> data.background = v);
            case "solid_background" -> toggle(data.solid, value -> data.solid = value);
            case "animated" -> toggle(data.animated, value -> data.animated = value);
            case "blur_tooltip_background" -> toggle(data.blur, value -> data.blur = value);
            case "use_palette" -> toggle(data.usePalette, value -> data.usePalette = value);
            case "stylesheet" -> {
                var sheet = data.stylesheetText == null ? data.stylesheet : new ThemeEditorData.Asset(data.authoredSheet, null);
                asset(sheet, true, v -> { data.stylesheetText = null; data.stylesheet = v; });
                var edit = button("srps.theme_editor.edit_stylesheet", () -> { if (commit()) editStylesheet(); });
                edit.setId("theme-editor-edit-lss");
                detail.addChild(edit);
            }
            case "renderer" -> {
                var selector = resources(PathUiSkin.rendererIds(), data.renderer);
                selector.setOnValueChanged(id -> data.renderer = id);
                detail.addChild(selector);
                reset(() -> data.renderer = PathUiTheme.PLAIN);
            }
            case "cover" -> local(data.cover, "*.png", path -> data.cover = path);
            case "name_key" -> {
                var nameKey = field(data.nameKey, "srps.theme_editor.role.name_key");
                var error = errorLabel();
                nameKey.setTextResponder(value -> {
                    data.nameKey = value.strip();
                    error.setDisplay(data.nameKey.length() > 80);
                });
                pending = () -> !error.isDisplayed();
                detail.addChildren(nameKey, error);
            }
            case "description" -> {
                var description = field(data.description, "srps.theme_editor.role.description");
                description.setTextResponder(value -> data.description = value);
                detail.addChild(description);
            }
        }
    }

    private void translation(String locale) {
        var local = data.translations.getOrDefault(locale, ThemeEditorData.Translation.EMPTY);
        var title = field(local.title(), "srps.theme_editor.name");
        var description = field(local.description(), "srps.theme_editor.role.description");
        title.setId("theme-editor-local-title");
        description.setId("theme-editor-local-description");
        Consumer<String> update = ignored -> {
            if (title.getText().isBlank() && description.getText().isBlank()) data.translations.remove(locale);
            else data.translations.put(locale, new ThemeEditorData.Translation(title.getText(), description.getText()));
        };
        title.setTextResponder(update);
        description.setTextResponder(update);
        detail.addChildren(new Label().setText(Texts.component("srps.theme_editor.name")), title,
            new Label().setText(Texts.component("srps.theme_editor.role.description")), description);
        reset(() -> data.translations.remove(locale));
    }

    private void editStylesheet() {
        String content = data.stylesheetText;
        try {
            if (content == null && data.stylesheet != null && !data.stylesheet.id().equals(PathUiTheme.BASE_STYLESHEET)) {
                var sheet = data.stylesheet;
                var local = sheet.file() == null ? data.files.get(sheet.id()) : sheet.file();
                if (local != null) content = Files.readString(local);
                else try (var reader = client.getResourceManager().openAsReader(sheet.id())) {
                    content = reader.lines().collect(java.util.stream.Collectors.joining("\n"));
                }
            }
        } catch (IOException | java.io.UncheckedIOException failure) {
            detail.addChild(new Label().setText(Texts.component("srps.theme_editor.sheet_failed")));
            return;
        }
        pending = () -> true;
        detail.clearAllChildren();
        detail.addChild(new Label().setText(Texts.component("srps.theme_editor.role.stylesheet")));
        var source = new TextArea();
        source.setId("theme-editor-lss").addClass("theme-editor-source").addClass("conversion-input");
        source.setLines((content == null ? "" : content).split("\\R", -1), false);
        source.setLinesResponder(lines -> data.stylesheetText = String.join("\n", lines));
        detail.addChildren(source, button("gui.done", this::showDetail));
        PathUiSupport.decorateButtons(detail);
        source.focus();
    }

    private void toggle(boolean value, Consumer<Boolean> change) {
        var toggle = new Button().setText(CommonComponents.optionStatus(value));
        toggle.setId("theme-editor-toggle");
        toggle.setOnClick(e -> {
            if (e.button == 0) { change.accept(!value); showDetail(); }
        });
        detail.addChild(toggle);
    }

    private void color(String key) {
        var scheme = data.scheme(palette.get());
        int rgb = data.colors.getOrDefault(key, scheme.resolved().getOrDefault(key, palette.get().accent()));
        var value = new Label();
        var control = new ThemeColorControl("theme-role", color -> {
            data.colors.put(key, color);
            showDetailColor(value, key, color);
        });
        control.showColor(rgb);
        showDetailColor(value, key, rgb);
        pending = control::valid;
        detail.addChildren(value, control);
        reset(() -> data.colors.remove(key));
    }

    private void showDetailColor(Label label, String key, int argb) {
        boolean fromPalette = !data.colors.containsKey(key);
        var resolved = data.scheme(palette.get()).resolved();
        int actual = resolved.getOrDefault(key, argb) & 0xFFFFFF;
        String inherited = resolved.containsKey(key) ? "srps.theme_editor.inherit" : "srps.theme_editor.original";
        label.setText(Texts.component(fromPalette ? inherited : "srps.theme_editor.unified_highlight"));
        label.setDisplay(fromPalette || actual != (argb & 0xFFFFFF));
    }

    private void asset(ThemeEditorData.Asset source, boolean sheet, Consumer<ThemeEditorData.Asset> change) {
        var base = sheet ? PathUiTheme.BASE_STYLESHEET : null;
        var id = source == null ? base : source.id();
        if (sheet) {
            var sheets = new TreeSet<>(client.getResourceManager().listResources("lss", r -> r.getPath().endsWith(".lss")).keySet());
            if (id != null) sheets.add(id);
            var selector = resources(List.copyOf(sheets), id);
            selector.setOnValueChanged(value -> {
                if (source == null || !source.id().equals(value)) change.accept(new ThemeEditorData.Asset(value, null));
                showDetail();
            });
            detail.addChild(selector);
        }
        String initial = id == null ? "" : id.toString();
        var reference = field(initial, "srps.theme_editor.resource_id");
        reference.setId("theme-editor-resource");
        var error = errorLabel();
        pending = () -> {
            String value = reference.getText().strip();
            if (value.equals(initial)) return true;
            if (value.isEmpty()) { change.accept(null); return true; }
            var parsed = ResourceLocation.tryParse(value);
            if (!ThemeEditorData.safeAssetId(parsed)) {
                error.setDisplay(true);
                return false;
            }
            change.accept(new ThemeEditorData.Asset(parsed, null));
            return true;
        };
        var apply = button("srps.theme_editor.use_resource", () -> { if (commit()) showDetail(); });
        detail.addChildren(reference, error, apply);
        String filter = sheet ? "*.lss" : "*.png";
        var importFile = importer(filter, path -> change.accept(ThemeEditorData.Asset.imported(path, sheet)));
        detail.addChild(importFile);
        if (source != null && source.file() != null) importFile.style(s -> s.tooltips(Component.literal(source.file().getFileName().toString())));
        reset(() -> change.accept(null));
        if (!sheet && id != null) preview.show(detail, id, source.file() == null ? data.files.get(id) : source.file());
    }

    private PathSelector<ResourceLocation> resources(List<ResourceLocation> candidates, ResourceLocation selectedId) {
        var selector = new PathSelector<ResourceLocation>();
        selector.setId("theme-editor-resources").addClass("preset-selector");
        selector.setCandidateUIProvider(id -> new Label().setText(id == null ? Component.empty() : Component.literal(id.toString())).addClass("path-selector-option"));
        selector.setCandidates(candidates);
        selector.setSelected(selectedId, false);
        return selector;
    }

    private void local(Path file, String filter, Consumer<Path> change) {
        var pick = importer(filter, change);
        detail.addChild(pick);
        if (file != null) {
            detail.addChild(new Label().setText(Component.literal(file.getFileName().toString())));
            if (file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")) preview.show(detail, null, file);
        }
        reset(() -> change.accept(null));
    }

    private Button importer(String filter, Consumer<Path> change) {
        Section originalSection = section;
        String key = selected;
        return button("srps.theme_editor.import_file", () -> chooseFile.accept(filter, path -> {
            change.accept(path);
            if (originalSection == section && key.equals(selected)) {
                list(page);
                showDetail();
            }
        }));
    }

    private void reset(Runnable action) {
        var clear = button("srps.theme_editor.reset", () -> {
            action.run();
            showDetail();
            list(page);
        });
        clear.setId("theme-role-reset");
        detail.addChild(clear);
    }

    private static TextField field(String value, String hint) {
        var field = new TextField();
        field.addClass("conversion-input");
        field.setAnyString();
        field.setText(value);
        field.textFieldStyle(s -> s.placeholder(Texts.component(hint)));
        return field;
    }

    private static Label errorLabel() {
        var error = new Label();
        error.setText(Texts.component("srps.theme_editor.invalid_value"));
        error.setDisplay(false);
        return error;
    }

    private static Button button(String key, Runnable action) {
        var button = new Button().setText(Texts.component(key));
        button.setOnClick(e -> { if (e.button == 0) action.run(); });
        return button;
    }

    private static <K, V> void put(Map<K, V> map, K key, V value) {
        if (value == null) map.remove(key);
        else map.put(key, value);
    }
}
