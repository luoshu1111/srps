package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.minecraft.resources.ResourceLocation;

public record PathPackPage(String title, Section lead, List<Section> sections) {
    public static final Codec<PathPackPage> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.string(1, 160).fieldOf("title").forGetter(PathPackPage::title),
        Section.FIELDS.forGetter(PathPackPage::lead),
        Section.FIELDS.codec().listOf().optionalFieldOf("sections", List.of()).forGetter(PathPackPage::sections)
    ).apply(instance, PathPackPage::new));

    public record Section(Optional<String> body, Optional<ResourceLocation> image, float imageRatio) {
        private static final MapCodec<Section> FIELDS = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.string(1, 160).optionalFieldOf("body").forGetter(Section::body),
            ResourceLocation.CODEC.optionalFieldOf("image").forGetter(Section::image),
            Codec.floatRange(.25f, 8f).optionalFieldOf("image_ratio", 16f / 9).forGetter(Section::imageRatio)
        ).apply(instance, Section::new));

        private void appendTo(ScrollerView scroll) {
            image.ifPresent(location -> {
                var picture = new UIElement().addClass("path-pack-page-image");
                picture.layout(layout -> layout.aspectRatio(imageRatio));
                picture.getStyle().backgroundTexture(SpriteTexture.of(location));
                scroll.addScrollViewChild(picture);
            });
            body.ifPresent(key -> scroll.addScrollViewChild(
                new Label().setText(Texts.component(key)).addClass("path-pack-page-body")));
        }
    }

    static void open(Dialog parent, ResourceLocation id) {
        var dialog = new Dialog();
        dialog.setId("path-pack-page");
        dialog.addClass("path-picker-dialog");
        dialog.overlay.layout(layout -> layout.width(276).maxWidthPercent(95).maxHeightPercent(94));
        dialog.setOnClose(parent::focus);
        var scroll = new ScrollerView();
        scroll.addClass("path-pack-page-scroll");
        scroll.scrollerStyle(style -> style.mode(ScrollerMode.VERTICAL).horizontalScrollDisplay(ScrollDisplay.NEVER).scrollerViewStyle(3));
        scroll.viewContainer.layout(layout -> layout.widthPercent(100).gapAll(5));
        dialog.addContent(scroll);
        dialog.addButton(new Button().setText(Texts.component("srps.editor.close")).setOnClick(event -> {
            if (event.button == 0) dialog.close();
        }));
        PathUiSupport.decorateButtons(dialog);
        PathVisuals.frame(dialog.overlay, false);
        dialog.show(parent);
        PathUiResources.PAGES.watch(dialog, pages -> {
            var page = pages.get(id);
            if (page == null) {
                dialog.close();
                return;
            }
            dialog.titleBar.clearAllChildren();
            dialog.titleBar.addChild(new Label().setText(Texts.component(page.title())).addClass("path-pack-page-title"));
            dialog.titleBar.setDisplay(true);
            scroll.clearAllScrollViewChildren();
            page.lead().appendTo(scroll);
            page.sections().forEach(section -> section.appendTo(scroll));
        });
    }
}
