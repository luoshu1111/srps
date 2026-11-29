package net.luoshu.srps.neoforge.client.ui;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.luoshu.srps.neoforge.ui.theme.PathThemeColors;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.zip.ZipFile;

public final class CustomThemePackChecks {
    public static void run() {
        net.minecraft.SharedConstants.tryDetectVersion();
        try {
            var directory = Files.createTempDirectory("srps-theme-export-");
            try {
                var data = new ThemeEditorData();
                check(directory, data, false);
                data.usePalette = false;
                data.solid = true;
                data.animated = false;
                data.blur = true;
                data.renderer = ResourceLocation.parse("srps:astral");
                data.stylesheetText = ".sample { background: rect(#123456); }";
                var file = Path.of("src/main/resources/resourcepacks/violet_corona/pack.png");
                var image = ThemeEditorData.Asset.imported(file, false);
                data.background = image;
                data.cover = file;
                data.colors.put("custom_role", 0x123456);
                data.images.put("panel", image);
                data.icons.put(ResourceLocation.parse("example:textures/icon.png"), image);
                data.opacity.put("tooltip_header", 0f);
                data.inverted.add("watermark");
                data.files.put(ResourceLocation.parse("example:textures/extra.png"), file);
                data.translations.put("fr_fr", new ThemeEditorData.Translation("Test %1$d", ""));
                check(directory, data, true);
                checkOverwrite(directory, data);
            } finally {
                org.apache.commons.io.FileUtils.deleteDirectory(directory.toFile());
            }
        } catch (IOException error) {
            throw new AssertionError(error);
        }
    }

    private static void checkOverwrite(Path directory, ThemeEditorData original) throws IOException {
        var id = ResourceLocation.parse("example:night/blue");
        var palette = new PathThemeColors.Palette(0x9876A1);
        var source = original.snapshot("Example", palette).theme(id);
        var data = new ThemeEditorData();
        data.load(id, source);
        var draft = data.snapshot("", palette);
        if (!draft.theme(id).equals(source)) throw new AssertionError(source);
        var metadata = new com.google.gson.JsonObject();
        var pack = ThemePackOverride.write(directory, id, draft, metadata, () -> Files.newInputStream(original.cover));
        var folder = directory.resolve(pack.packId().substring("file/".length()));
        var file = folder.resolve("assets/example/srps/ui_theme/night/blue.json");
        if (!Files.exists(file) || Files.mismatch(original.cover, folder.resolve("pack.png")) != -1)
            throw new AssertionError(pack);
        data.usePalette = true;
        data.solid = false;
        data.opacity.put("panel", 0.25f);
        data.background = original.background;
        data.stylesheetText = original.stylesheetText;
        var changed = data.snapshot("", palette);
        if (!ThemePackOverride.write(directory, id, changed, metadata, null).equals(pack)) throw new AssertionError(pack);
        var loaded = PathUiTheme.PACK_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(file))).getOrThrow();
        if (!loaded.equals(changed.theme(id)) || !Files.exists(folder.resolve("assets/srps_custom/" + loaded.backgroundImage().orElseThrow().getPath()))
            || !Files.readString(folder.resolve("assets/srps_custom/" + loaded.stylesheet().getPath())).equals(original.stylesheetText))
            throw new AssertionError(loaded);
    }

    private static void check(Path directory, ThemeEditorData data, boolean full) throws IOException {
        var id = ResourceLocation.parse("srps_custom:check");
        var output = directory.resolve("check.zip");
        CustomThemePack.writeArchive(output, id, data.snapshot("100%", new PathThemeColors.Palette(0x9876A1)));
        try (var zip = new ZipFile(output.toFile())) {
            var descriptor = zip.getEntry("assets/srps_custom/srps/ui_theme/" + id.getPath() + ".json");
            var json = JsonParser.parseString(new String(zip.getInputStream(descriptor).readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            var theme = PathUiTheme.PACK_CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
            if (!full) {
                if (!json.keySet().equals(Set.of("name", "palette"))) throw new AssertionError(json);
                return;
            }
            var image = data.background.id();
            if (json.has("palette") || !theme.colors().equals(data.colors) || !theme.opacity().equals(data.opacity)
                || !theme.solidBackground() || theme.animated() || !theme.blurTooltipBackground()
                || !theme.renderer().equals(data.renderer) || !theme.invertedPatterns().equals(java.util.List.of("watermark"))
                || !theme.backgroundImage().orElseThrow().equals(image) || !theme.images().get("panel").equals(image)
                || !theme.icons().containsValue(image)) throw new AssertionError(json);
            var sheet = zip.getEntry("assets/srps_custom/" + theme.stylesheet().getPath());
            if (!data.stylesheetText.equals(new String(zip.getInputStream(sheet).readAllBytes(), StandardCharsets.UTF_8))
                || zip.getEntry("assets/srps_custom/lang/fr_fr.json") == null
                || zip.getEntry("assets/srps_custom/" + image.getPath()) == null
                || zip.getEntry("assets/example/textures/extra.png") == null
                || !Arrays.equals(Files.readAllBytes(data.cover), zip.getInputStream(zip.getEntry("pack.png")).readAllBytes()))
                throw new AssertionError(id);
        } finally {
            Files.delete(output);
        }
    }
}
