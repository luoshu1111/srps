package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.mojang.logging.LogUtils;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.common.PathUiLayers;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.luoshu.srps.neoforge.ui.theme.PathThemeColors;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

final class PathThemeEditor {
    private enum Color {
        ACCENT("srps.theme_editor.accent", "slider_fill"), SURFACE("srps.theme_editor.surface", "panel"),
        FRAME("srps.theme_editor.frame", "frame"), TEXT("srps.theme_editor.text", "text"),
        HIGHLIGHT("srps.theme_editor.highlight", "highlight");

        final String label, role;
        Color(String label, String role) { this.label = label; this.role = role; }
    }

    private final UIElement shell;
    private final Dialog dialog = new Dialog();
    private final TextField name = new TextField();
    private final Label colorValue = new Label(), status = new Label();
    private final Button save = new Button(), automatic = new Button();
    private final UIElement options = new UIElement().addClass("theme-editor-options");
    private final EnumMap<Color, Integer> colors = new EnumMap<>(Color.class);
    private final EnumMap<Color, Button> buttons = new EnumMap<>(Color.class);
    private final EnumMap<Color, UIElement> swatches = new EnumMap<>(Color.class);
    private enum Tab { PALETTE, ICONS, OPACITY, PARTS, PACK }
    private final EnumMap<Tab, Button> tabs = new EnumMap<>(Tab.class);
    private final ThemeColorControl colorControl;
    private final UIElement tabBar = new UIElement().addClass("theme-editor-tabs");
    private final UIElement levels = new UIElement().addClass("theme-editor-tabs");
    private final Button commonButton = new Button(), advancedButton = new Button();
    private final UIElement backgroundPreview = new UIElement().addClass("theme-common-preview");
    private final Button backgroundFile = new Button(), clearBackground = new Button();
    private Tab lastAdvanced = Tab.ICONS;
    private final UIElement basic = new UIElement().addClass("theme-editor-body");
    private final ThemeImagePreview preview = new ThemeImagePreview();
    private final ThemeEditorOptions advanced;
    private final ThemeOpacityControls opacity;
    private final ThemeIconControls icons;
    private Color selected = Color.ACCENT;
    private final ThemeEditorData data = new ThemeEditorData();
    private boolean choosingFile, loading;
    private CustomThemePack.Draft savedDraft;
    private CustomThemePack written;
    private Component editingName;

    PathThemeEditor(UIElement shell) {
        this.shell = shell;
        int accent = PathUiSkin.color("highlight", 0xFFD5B77B) & 0xFFFFFF;
        colors.put(Color.ACCENT, accent);
        colorControl = new ThemeColorControl("theme-editor", value -> {
            if (data.editingId != null && !data.usePalette) data.colors.put(selected.role, value);
            else colors.put(selected, value);
            refresh();
        });
        advanced = new ThemeEditorOptions(data, preview, this::palette, this::chooseFile, () -> select(Tab.ICONS));
        opacity = new ThemeOpacityControls(data);
        icons = new ThemeIconControls(data, this::palette, () -> {
            iconsPage();
            advanced.browse(ThemeEditorRoles.Section.ICONS);
        });
    }

    void edit(ResourceLocation id, PathUiTheme theme) {
        editingName = PathUiResources.THEMES.displayName(id, theme);
        data.load(id, theme);
        colors.put(Color.ACCENT, theme.color("highlight", 0xFFD5B77B) & 0xFFFFFF);
        theme.colorScheme().palette().ifPresent(p -> {
            colors.put(Color.ACCENT, p.accent());
            p.surface().ifPresent(rgb -> colors.put(Color.SURFACE, rgb));
            p.frame().ifPresent(rgb -> colors.put(Color.FRAME, rgb));
            p.text().ifPresent(rgb -> colors.put(Color.TEXT, rgb));
            p.highlight().ifPresent(rgb -> colors.put(Color.HIGHLIGHT, rgb));
        });
        show();
    }

    void show() {
        dialog.setId("path-theme-editor").addClass("path-confirm-dialog").addClass("path-picker-dialog");
        dialog.setTitle(data.editingId == null ? Texts.resolve("srps.theme_editor.title")
            : Texts.format("srps.theme_editor.edit_title", editingName));
        dialog.overlay.layout(l -> l.width(350).maxWidthPercent(96));
        dialog.style(s -> s.zIndex(PathUiLayers.PRESETS));
        dialog.setAutoClose(false);
        dialog.addEventListener(UIEvents.KEY_DOWN, e -> {
            if (e.keyCode == GLFW.GLFW_KEY_ESCAPE) { dialog.close(); e.stopPropagation(); }
        });

        name.setAnyString();
        name.setId("theme-editor-name").addClass("conversion-input");
        name.textFieldStyle(style -> style.placeholder(Component.empty()));
        name.setTextResponder(value -> save.setActive(!value.isBlank() && !loading));
        var fields = new UIElement().addClass("theme-editor-fields");
        if (data.editingId == null) fields.addChildren(new Label().setText(Texts.component("srps.theme_editor.name")), name);
        fields.addChildren(colorButton(Color.ACCENT), options);
        backgroundFile.setId("theme-background-import");
        backgroundFile.setOnClick(e -> {
            if (e.button == 0) chooseFile("*.png", path -> {
                data.background = ThemeEditorData.Asset.imported(path, false);
                if (basic.isDisplayed()) updateBackground();
            });
        });
        clearBackground.setId("theme-background-clear");
        clearBackground.setText(Texts.component("srps.theme_editor.reset"));
        clearBackground.setOnClick(e -> {
            if (e.button == 0) { data.background = null; updateBackground(); }
        });
        options.addChild(row(colorButton(Color.SURFACE), colorButton(Color.FRAME)));
        options.addChild(row(colorButton(Color.TEXT), colorButton(Color.HIGHLIGHT)));
        options.addChildren(new Label().setText(Texts.component("srps.theme_editor.role.background_image")),
            row(backgroundFile, clearBackground), backgroundPreview);
        commonButton.setText(Texts.component("srps.theme_editor.common")).setId("theme-level-common");
        advancedButton.setText(Texts.component("srps.theme_editor.advanced")).setId("theme-level-advanced");
        commonButton.setOnClick(e -> { if (e.button == 0 && valid()) select(Tab.PALETTE); });
        advancedButton.setOnClick(e -> { if (e.button == 0 && valid()) select(lastAdvanced); });
        levels.addChildren(commonButton, advancedButton);
        dialog.addContent(levels);
        for (var value : Tab.values()) {
            if (value == Tab.PALETTE) continue;
            String key = value.name().toLowerCase(Locale.ROOT);
            var button = new Button().setText(Texts.component("srps.theme_editor.tab." + key));
            button.setId("theme-tab-" + key);
            button.setOnClick(e -> { if (e.button == 0 && valid()) select(value); });
            tabs.put(value, button);
            tabBar.addChild(button);
        }
        tabBar.setDisplay(false);
        dialog.addContent(tabBar);

        var palette = new UIElement().addClass("theme-editor-palette");
        automatic.setText(Texts.component("srps.theme_editor.automatic")).setId("theme-editor-auto");
        automatic.setOnClick(e -> {
            if (e.button != 0 || selected == Color.ACCENT) return;
            if (data.editingId != null && !data.usePalette) data.colors.remove(selected.role);
            else colors.remove(selected);
            refresh();
        });
        palette.addChildren(colorValue, colorControl, automatic);
        basic.addChildren(fields, palette);
        dialog.addContent(basic).addContent(advanced).addContent(icons).addContent(opacity);
        dialog.setOnClose(() -> {
            preview.clear();
            icons.close();
            PathThemeSettings.show(shell);
        });
        select(Tab.PALETTE);
        dialog.addContent(status);
        status.setDisplay(false);
        save.setText(Texts.component("srps.theme_editor.save")).setId("theme-editor-save").addClass("primary-action");
        save.setActive(data.editingId != null);
        save.setOnClick(e -> { if (e.button == 0 && !loading && valid()) save(); });
        var cancel = new Button().setText(Texts.component("gui.cancel"));
        cancel.setId("theme-editor-cancel");
        cancel.setOnClick(e -> { if (e.button == 0) dialog.close(); });
        dialog.addButton(cancel).addButton(save);
        dialog.addEventListener(UIEvents.TICK, e -> finishLoading());
        PathVisuals.frame(dialog.overlay, false);
        PathUiSupport.decorateButtons(dialog);
        dialog.show(shell);
        refresh();
        if (data.editingId == null) name.focus();
    }

    private boolean valid() {
        if (advanced.isDisplayed()) return advanced.commit();
        if (icons.isDisplayed()) return icons.valid();
        if (opacity.isDisplayed()) return opacity.valid();
        return colorControl.valid();
    }

    private void iconsPage() {
        icons.setDisplay(false);
        advanced.setDisplay(true);
        icons.close();
    }

    private void select(Tab value) {
        boolean common = value == Tab.PALETTE;
        mark(commonButton, common);
        mark(advancedButton, !common);
        tabBar.setDisplay(!common);
        if (!common) lastAdvanced = value;
        tabs.forEach((key, button) -> mark(button, key == value));
        preview.clear();
        icons.close();
        basic.setDisplay(value == Tab.PALETTE);
        opacity.setDisplay(value == Tab.OPACITY);
        icons.setDisplay(value == Tab.ICONS);
        advanced.setDisplay(value == Tab.PARTS || value == Tab.PACK);
        switch (value) {
            case PALETTE -> { refresh(); updateBackground(); }
            case ICONS -> icons.open();
            case OPACITY -> opacity.open();
            case PARTS -> advanced.browse(ThemeEditorRoles.Section.COLORS, ThemeEditorRoles.Section.IMAGES, ThemeEditorRoles.Section.PATTERNS);
            case PACK -> {
                if (data.editingId != null) advanced.browse(ThemeEditorRoles.Section.GENERAL);
                else advanced.browse(ThemeEditorRoles.Section.GENERAL, ThemeEditorRoles.Section.FILES, ThemeEditorRoles.Section.LANGUAGES);
            }
        }
    }

    private void updateBackground() {
        preview.clear();
        backgroundPreview.clearAllChildren();
        var image = data.background;
        backgroundFile.setText(Texts.component(image == null ? "srps.theme_editor.select_background" : "srps.theme_editor.replace_background"));
        clearBackground.setDisplay(image != null);
        backgroundPreview.setDisplay(image != null);
        if (image != null)
            preview.show(backgroundPreview, image.id(), image.file() == null ? data.files.get(image.id()) : image.file());
    }

    private Button colorButton(Color color) {
        var button = new Button();
        button.setId("theme-editor-" + color.name().toLowerCase(Locale.ROOT)).addClass("theme-editor-color");
        var swatch = new UIElement().addClass("theme-editor-swatch");
        swatch.setAllowHitTest(false);
        button.addChild(swatch);
        buttons.put(color, button);
        swatches.put(color, swatch);
        button.setOnClick(e -> {
            if (e.button != 0) return;
            selected = color;
            refresh();
        });
        return button;
    }

    private static UIElement row(Button left, Button right) {
        return new UIElement().addClass("theme-editor-row").addChildren(left, right);
    }

    private PathThemeColors.Palette palette() {
        return new PathThemeColors.Palette(colors.get(Color.ACCENT), Optional.ofNullable(colors.get(Color.SURFACE)),
            Optional.ofNullable(colors.get(Color.FRAME)), Optional.ofNullable(colors.get(Color.TEXT)), Optional.ofNullable(colors.get(Color.HIGHLIGHT)));
    }

    private static void mark(Button button, boolean selected) {
        if (selected) button.addClass("selected-info-tab");
        else button.removeClass("selected-info-tab");
    }

    private void refresh() {
        var generated = new PathThemeColors(Optional.of(palette()), Map.of()).resolved();
        boolean explicitOnly = data.editingId != null && !data.usePalette;
        for (var color : Color.values()) {
            var configured = explicitOnly ? data.colors.get(color.role) : colors.get(color);
            int rgb = configured == null ? generated.get(color.role) : configured;
            var label = Texts.component(color.label);
            var button = buttons.get(color);
            var caption = configured != null ? label : Texts.component("srps.theme_editor.derived", label);
            button.setText(caption);
            mark(button, color == selected);
            swatches.get(color).getStyle().backgroundTexture(new ColorRectTexture(0xFF000000 | rgb));
            if (color == selected) {
                colorControl.showColor(rgb);
                colorValue.setText(caption);
            }
        }
        automatic.setDisplay(selected != Color.ACCENT);
        automatic.setActive(explicitOnly ? data.colors.containsKey(selected.role) : colors.containsKey(selected));
    }

    private void chooseFile(String filter, Consumer<Path> selectedFile) {
        if (choosingFile) return;
        choosingFile = true;
        var client = Minecraft.getInstance();
        String title = Texts.resolve("srps.theme_editor.import_file");
        CompletableFuture.supplyAsync(() -> {
            try (var stack = MemoryStack.stackPush()) {
                var filters = filter == null ? null : stack.pointers(stack.UTF8(filter));
                return TinyFileDialogs.tinyfd_openFileDialog(title, "", filters, null, false);
            }
        }).whenCompleteAsync((path, error) -> {
            choosingFile = false;
            if (dialog.getParent() == null) return;
            if (error != null) status.setText(Texts.component("srps.theme_editor.file_failed")).setDisplay(true);
            else if (path != null) selectedFile.accept(Path.of(path));
        }, client);
    }

    private void save() {
        String title = name.getText().strip();
        if (data.editingId == null && title.isEmpty()) return;
        var client = Minecraft.getInstance();
        try {
            var draft = data.snapshot(title, palette());
            if (!draft.equals(savedDraft)) {
                written = data.editingId == null ? CustomThemePack.write(client.getResourcePackDirectory(), draft)
                    : ThemePackOverride.save(client, data.editingId, draft);
                savedDraft = draft;
            }
            written.enable(client);
            loading = true;
            save.setActive(false);
            status.setText(Texts.component("srps.theme_editor.loading")).setDisplay(true);
        } catch (IOException | RuntimeException error) {
            fail(error);
        }
    }

    private void finishLoading() {
        if (!loading || Minecraft.getInstance().getOverlay() != null) return;
        loading = false;
        var theme = PathUiResources.THEMES.entries().get(written.themeId());
        if (!savedDraft.theme(written.themeId()).equals(theme) || !PathUiSkin.available(theme) || !PathUiResources.THEMES.fromPack(written)) {
            fail(new IOException(written.packId()));
            return;
        }
        PathUiConfig.THEME.set(written.themeId().toString());
        PathUiConfig.SPEC.save();
        dialog.close();
    }

    private void fail(Exception error) {
        LogUtils.getLogger().warn(Texts.resolve("srps.theme_editor.failed"), error);
        status.setText(Texts.component("srps.theme_editor.failed")).setDisplay(true);
        save.setActive(data.editingId != null || !name.getText().isBlank());
    }
}
