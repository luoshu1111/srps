package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.mojang.blaze3d.platform.NativeImage;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class ThemeImagePreview {
    private final Minecraft client = Minecraft.getInstance();
    private ResourceLocation previewTexture;

    void clear() {
        if (previewTexture != null) {
            client.getTextureManager().release(previewTexture);
            previewTexture = null;
        }
    }

    void show(UIElement target, ResourceLocation id, Path file) {
        if (file != null) {
            try (var input = Files.newInputStream(file)) {
                var texture = new DynamicTexture(NativeImage.read(input));
                id = previewTexture = client.getTextureManager().register("srps_theme_editor_preview", texture);
            } catch (IOException | RuntimeException invalid) {
                target.addChild(new Label().setText(Texts.component("srps.theme_editor.preview_failed")));
                return;
            }
        }
        if (id == null || file == null && client.getResourceManager().getResource(id).isEmpty()) return;
        var preview = new UIElement().addClass("theme-editor-preview");
        preview.getStyle().backgroundTexture(SpriteTexture.of(id));
        target.addChild(preview);
    }
}
