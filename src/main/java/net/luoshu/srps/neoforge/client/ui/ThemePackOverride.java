package net.luoshu.srps.neoforge.client.ui;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.JsonOps;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

final class ThemePackOverride {
    private ThemePackOverride() {}

    static CustomThemePack save(Minecraft client, ResourceLocation id, CustomThemePack.Draft draft) throws IOException {
        var source = PathUiResources.THEMES.source(id).orElseThrow(() -> new IOException(id.toString()));
        var metadata = source.getMetadataSection(PackMetadataSection.TYPE);
        var description = metadata == null ? PathUiResources.THEMES.displayName(id, draft.theme(id)) : metadata.description();
        var pack = new PackMetadataSection(description, SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES));
        var root = new JsonObject();
        root.add("pack", PackMetadataSection.CODEC.encodeStart(JsonOps.INSTANCE, pack).getOrThrow());
        return write(client.getResourcePackDirectory(), id, draft, root, source.getRootResource("pack.png"));
    }

    static CustomThemePack write(Path directory, ResourceLocation id, CustomThemePack.Draft draft,
                                 JsonObject metadata, IoSupplier<InputStream> cover) throws IOException {
        if (!ThemeEditorData.safeAssetId(id)) throw new IOException(id.toString());
        String folder = "srps-theme-" + UUID.nameUUIDFromBytes(id.toString().getBytes(StandardCharsets.UTF_8));
        var root = directory.resolve(folder);
        var assets = root.resolve("assets");
        var descriptor = assets.resolve(id.getNamespace()).resolve("srps/ui_theme").resolve(id.getPath() + ".json");
        var definition = PathUiTheme.PACK_CODEC.encodeStart(JsonOps.INSTANCE, draft.theme(id)).getOrThrow();
        for (var entry : draft.files().entrySet()) {
            var key = entry.getKey();
            if (!ThemeEditorData.safeAssetId(key)) throw new IOException(key.toString());
            var file = entry.getValue();
            if (key.getPath().endsWith(".png")) {
                try (var input = Files.newInputStream(file); var image = NativeImage.read(input)) {
                    if (image.getWidth() < 1 || image.getHeight() < 1) throw new IOException(file.toString());
                }
            }
            replace(assets.resolve(key.getNamespace()).resolve(key.getPath()), () -> Files.newInputStream(file));
        }
        if (draft.stylesheetText() != null) {
            var sheet = draft.stylesheet();
            if (!ThemeEditorData.safeAssetId(sheet)) throw new IOException(sheet.toString());
            replaceText(assets.resolve(sheet.getNamespace()).resolve(sheet.getPath()), draft.stylesheetText());
        }
        if (cover != null) replace(root.resolve("pack.png"), cover);
        replaceText(root.resolve("pack.mcmeta"), metadata.toString());
        replaceText(descriptor, definition.toString());
        return new CustomThemePack(id, "file/" + folder);
    }

    private static void replaceText(Path target, String value) throws IOException {
        replace(target, () -> new java.io.ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static void replace(Path target, IoSupplier<InputStream> source) throws IOException {
        Files.createDirectories(target.getParent());
        var temp = Files.createTempFile(target.getParent(), ".srps-", ".tmp");
        try {
            try (var input = source.get()) {
                Files.copy(input, temp, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
