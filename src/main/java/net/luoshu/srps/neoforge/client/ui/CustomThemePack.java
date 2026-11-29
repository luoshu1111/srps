package net.luoshu.srps.neoforge.client.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.JsonOps;
import net.luoshu.srps.neoforge.ui.theme.PathThemeColors;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.FileUtil;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

record CustomThemePack(ResourceLocation themeId, String packId) {
    private static final String NAMESPACE = "srps_custom";
    private static final Gson JSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    record Draft(String name, PathThemeColors scheme, int accent, List<String> inverted, boolean solid, boolean animated,
                 boolean blur, ResourceLocation stylesheet, ResourceLocation renderer, Optional<ResourceLocation> background,
                 Map<String, ResourceLocation> images, Map<ResourceLocation, ResourceLocation> icons, Map<String, Float> opacity,
                 Map<ResourceLocation, Path> files, Path cover, String description, String stylesheetText, String nameKey,
                 Map<String, ThemeEditorData.Translation> translations) {
        PathUiTheme theme(ResourceLocation id) {
            return new PathUiTheme(nameKey.isBlank() ? id.toLanguageKey("theme") : nameKey, stylesheet, renderer, scheme,
                inverted, solid, animated, background, images, icons, opacity, blur);
        }
    }

    static boolean generated(ResourceLocation id, PathUiTheme theme) {
        return id.getNamespace().equals(NAMESPACE) && theme.name().equals(id.toLanguageKey("theme"));
    }

    static CustomThemePack write(Path directory, Draft draft) throws IOException {
        var id = ResourceLocation.fromNamespaceAndPath(NAMESPACE, UUID.randomUUID().toString());
        Files.createDirectories(directory);
        String shortName = draft.name().substring(0, draft.name().offsetByCodePoints(0, Math.min(48, draft.name().codePointCount(0, draft.name().length()))));
        var filename = FileUtil.findAvailableName(directory, shortName + "-" + id.getPath().substring(0, 8), ".zip");
        var temporary = Files.createTempFile(directory, ".srps-theme-", ".tmp");
        try {
            writeArchive(temporary, id, draft);
            Files.move(temporary, directory.resolve(filename));
            return new CustomThemePack(id, "file/" + filename);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    static void writeArchive(Path output, ResourceLocation id, Draft draft) throws IOException {
        var theme = draft.theme(id);
        var metadata = new JsonObject();
        var pack = new JsonObject();
        pack.addProperty("pack_format", SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES));
        var description = new JsonObject();
        description.addProperty("text", draft.name());
        if (!draft.description().isBlank()) {
            var extra = new JsonArray();
            extra.add("\n");
            extra.add(draft.description());
            description.add("extra", extra);
        }
        pack.add("description", description);
        metadata.add("pack", pack);
        String assets = "assets/" + NAMESPACE + "/";
        try (var zip = new ZipOutputStream(Files.newOutputStream(output))) {
            entry(zip, "pack.mcmeta", metadata);
            if (draft.cover() == null) writeCover(zip, theme.colors(), draft.accent());
            else file(zip, "pack.png", draft.cover());
            entry(zip, assets + "srps/ui_theme/" + id.getPath() + ".json",
                PathUiTheme.PACK_CODEC.encodeStart(JsonOps.INSTANCE, theme).getOrThrow());
            var locales = new TreeSet<>(draft.translations().keySet());
            locales.addAll(List.of("en_us", "zh_cn"));
            for (var locale : locales) writeLanguage(zip, theme, draft, locale);
            if (draft.stylesheetText() != null) {
                zip.putNextEntry(new ZipEntry(assets + draft.stylesheet().getPath()));
                zip.write(draft.stylesheetText().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            for (var asset : draft.files().entrySet()) {
                var key = asset.getKey();
                if (key.getNamespace().equals(NAMESPACE) && locales.stream().anyMatch(l -> key.getPath().equals("lang/" + l + ".json"))) continue;
                if (!ThemeEditorData.safeAssetId(key)) throw new IOException(key.toString());
                file(zip, "assets/" + key.getNamespace() + "/" + key.getPath(), asset.getValue());
            }
        }
    }

    private static void writeLanguage(ZipOutputStream zip, PathUiTheme theme, Draft draft, String locale) throws IOException {
        if (!locale.matches("[a-z0-9_-]+")) throw new IOException(locale);
        var path = "lang/" + locale + ".json";
        var extra = draft.files().get(ResourceLocation.fromNamespaceAndPath(NAMESPACE, path));
        var lang = new JsonObject();
        if (extra != null) try (var reader = Files.newBufferedReader(extra)) {
            lang = JsonParser.parseReader(reader).getAsJsonObject();
        }
        var local = draft.translations().getOrDefault(locale, ThemeEditorData.Translation.EMPTY);
        String title = local.title().isBlank() ? draft.name() : local.title();
        String description = local.description().isBlank() ? draft.description() : local.description();
        lang.addProperty(theme.name(), title.replace("%", "%%"));
        if (!local.title().isBlank() || draft.translations().containsKey("en_us"))
            lang.addProperty(theme.name() + ".literal_title", title.replace("%", "%1$s"));
        if (!description.isBlank()) {
            lang.addProperty(theme.name() + ".description", description.replace("%", "%%"));
            lang.addProperty(theme.name() + ".literal_description", description.replace("%", "%1$s"));
        }
        entry(zip, "assets/" + NAMESPACE + "/" + path, lang);
    }

    private static void file(ZipOutputStream zip, String entry, Path path) throws IOException {
        if (entry.endsWith(".png")) {
            try (var input = Files.newInputStream(path); var image = NativeImage.read(input)) {
                if (image.getWidth() < 1 || image.getHeight() < 1) throw new IOException(path.toString());
            }
        }
        zip.putNextEntry(new ZipEntry(entry));
        Files.copy(path, zip);
        zip.closeEntry();
    }

    private static void writeCover(ZipOutputStream zip, Map<String, Integer> colors, int accent) throws IOException {
        var cover = new BufferedImage(24, 24, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 24; y++) {
            for (int x = 0; x < 24; x++) {
                int distance = Math.abs(2 * x - 23) + Math.abs(2 * y - 23);
                int color = colors.getOrDefault("panel", 0x201D29);
                if (distance <= 20) color = accent;
                if (distance <= 10) color = colors.getOrDefault("highlight", 0xFFFFFF);
                cover.setRGB(x, y, color);
            }
        }
        zip.putNextEntry(new ZipEntry("pack.png"));
        ImageIO.write(cover, "png", zip);
        zip.closeEntry();
    }

    private static void entry(ZipOutputStream zip, String path, JsonElement value) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(JSON.toJson(value).getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    void enable(Minecraft client) throws IOException {
        var repository = client.getResourcePackRepository();
        repository.reload();
        if (!repository.isAvailable(packId)) throw new IOException(packId);
        var selected = List.copyOf(repository.getSelectedIds());
        if (selected.contains(packId) && !selected.getLast().equals(packId) && !PathUiResources.THEMES.fromPack(this))
            repository.removePack(packId);
        if (repository.addPack(packId)) client.options.updateResourcePacks(repository);
        else client.reloadResourcePacks();
    }
}
