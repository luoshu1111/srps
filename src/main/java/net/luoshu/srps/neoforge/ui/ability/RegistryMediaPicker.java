package net.luoshu.srps.neoforge.ui.ability;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.util.*;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.client.NodeMediaPlayback;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.ability.PathGraphNode.*;
import net.luoshu.srps.neoforge.ui.common.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class RegistryMediaPicker {
    private static final int PAGE = 4;
    private final ResourceKind kind;
    private final ResourceValue current;
    private final Consumer<ResourceValue> select;
    private final Dialog dialog = new Dialog();
    private final UIElement list = new UIElement().addClass("media-result-list");
    private final Label status = new Label();
    private final Button previous = new Button(), next = new Button();
    private final List<ResourceLocation> matches = new ArrayList<>();
    private Iterator<ResourceLocation> entries;
    private String query;
    private boolean musicFirst;
    private int offset;

    private RegistryMediaPicker(ResourceKind kind, ResourceValue current, Consumer<ResourceValue> select) {
        this.kind = kind;
        this.current = current;
        this.select = select;
    }

    static Component name(ResourceKind kind, ResourceLocation id) {
        var lang = Language.getInstance();
        String key = id.toLanguageKey(kind == ResourceKind.SOUND ? "sound" : "particle");
        if (lang.has(key)) return Component.translatable(key);
        if (kind == ResourceKind.SOUND) {
            var sound = Minecraft.getInstance().getSoundManager().getSoundEvent(id);
            if (sound != null && sound.getSubtitle() != null) return sound.getSubtitle();
            if (id.getPath().startsWith("music_disc.")) {
                String song = id.withPath(id.getPath().substring("music_disc.".length())).toLanguageKey("jukebox_song");
                if (lang.has(song)) return Component.translatable(song);
            }
            if (id.getNamespace().equals("minecraft") && (id.getPath().startsWith("music.overworld.") || id.getPath().startsWith("music.nether."))) {
                String biome = "biome.minecraft." + id.getPath().substring(id.getPath().lastIndexOf('.') + 1);
                if (lang.has(biome)) return Texts.component("srps.media.biome_music",Component.translatable(biome));
            }
            String subtitle = "subtitles." + id.getPath();
            if (id.getNamespace().equals("minecraft") && lang.has(subtitle)) return Component.translatable(subtitle);
        }
        String fallback = "srps." + key;
        return lang.has(fallback) ? Component.translatable(fallback) : Component.literal(id.getPath());
    }

    static Component caption(ResourceKind kind, ResourceLocation id) {
        return Texts.component(kind == ResourceKind.SOUND ? "srps.media.choose_sound" : "srps.media.choose_particle", name(kind,id));
    }

    static void open(UIElement owner, ResourceKind kind, ResourceValue current, Consumer<ResourceValue> select) {
        new RegistryMediaPicker(kind,current,select).show(owner);
    }
    private void show(UIElement owner) {
        dialog.setId("media-picker-dialog");
        dialog.addClass("path-confirm-dialog").addClass("path-picker-dialog");
        dialog.overlay.layout(l -> l.width(224).maxWidthPercent(94));
        dialog.style(s -> s.zIndex(PathUiLayers.DROPDOWN));
        dialog.setTitle(Texts.resolve(kind == ResourceKind.SOUND ? "srps.media.sounds" : "srps.media.particles"));
        dialog.setAutoClose(false).setClickOutsideClose(false);
        var search = new TextField();
        search.setAnyString();
        search.addClass("graph-search");
        search.layout(l -> l.widthPercent(100));
        search.textFieldStyle(s -> s.placeholder(Texts.component("srps.media.search")));
        search.setTextResponder(this::reset);
        dialog.addContent(search);
        dialog.addContent(list);
        dialog.addContent(status);
        previous.setText(Component.literal("‹"));
        next.setText(Component.literal("›"));
        previous.setOnClick(e -> { if (e.button == 0 && offset >= PAGE) { offset -= PAGE; render(); } });
        next.setOnClick(e -> { if (e.button == 0 && matches.size() > offset + PAGE) { offset += PAGE; render(); } });
        dialog.addButton(previous);
        dialog.addButton(next);
        var cancel = new Button().setText(Texts.component("srps.path_ability_canvas.text_18"));
        cancel.setOnClick(e -> { if (e.button == 0) dialog.close(); });
        dialog.addButton(cancel);
        dialog.addEventListener(UIEvents.TICK,e -> scan());
        PathVisuals.frame(dialog.overlay,false);
        PathUiSupport.decorateButtons(dialog);
        dialog.show(owner.getModularUI().select("#ability-shell").findFirst().orElseThrow());
        reset("");
        search.focus();
    }
    private void reset(String text) {
        query = text.strip().toLowerCase(Locale.ROOT);
        matches.clear();
        offset = 0;
        musicFirst = kind == ResourceKind.SOUND && query.isEmpty();
        entries = candidates();
        render();
    }
    private Iterator<ResourceLocation> candidates() {
        return kind == ResourceKind.SOUND ? Minecraft.getInstance().getSoundManager().getAvailableSounds().iterator()
            : BuiltInRegistries.PARTICLE_TYPE.keySet().iterator();
    }
    private void scan() {
        if (entries == null || matches.size() > offset + PAGE) return;
        int before = matches.size();
        try {
            for (int budget = 0; budget < 48 && matches.size() <= offset + PAGE; budget++) {
                if (!entries.hasNext()) {
                    if (!musicFirst) { entries = null; break; }
                    musicFirst = false;
                    entries = candidates();
                    continue;
                }
                var id = entries.next();
                if (kind == ResourceKind.SOUND && query.isEmpty()
                    && musicFirst != (id.getPath().startsWith("music.") || id.getPath().startsWith("music_disc."))) continue;
                if (id.toString().contains(query) || name(kind,id).getString().toLowerCase(Locale.ROOT).contains(query)) matches.add(id);
            }
        } catch (ConcurrentModificationException reloaded) {
            reset(query);
            return;
        }
        if (before != matches.size() || entries == null) render();
    }
    private void render() {
        list.clearAllChildren();
        for (int index = offset; index < Math.min(matches.size(),offset + PAGE); index++) {
            var id = matches.get(index);
            var title = name(kind,id);
            var row = new Button().setText(title.copy().append("\n").append(Component.literal(id.toString())));
            row.addClass("media-result");
            row.textStyle(style -> style.adaptiveWidth(false).adaptiveHeight(false)
                .textWrap(TextWrap.NONE).textAlignHorizontal(Horizontal.LEFT));
            if (current.id().equals(id)) row.addClass("selected-rule");
            row.style(s -> s.tooltips(title,Component.literal(id.toString())));
            row.setOnClick(e -> { if (e.button == 0) choose(id); });
            PathVisuals.button(row);
            list.addChild(row);
        }
        previous.setActive(offset > 0);
        next.setActive(matches.size() > offset + PAGE);
        status.setDisplay(matches.size() <= offset);
        if (matches.size() <= offset) status.setText(Texts.component(entries == null ? "srps.media.no_results" : "srps.media.searching"));
    }
    private void choose(ResourceLocation id) {
        var resource = current.id().equals(id) ? current : new ResourceValue(id,"");
        if (kind == ResourceKind.SOUND || valid(resource)) {
            select.accept(resource);
            dialog.close();
            return;
        }
        entries = null;
        dialog.contentContainer.clearAllChildren();
        dialog.buttonContainer.clearAllChildren();
        dialog.addContent(new Label().setText(Component.literal(id.toString())));
        var type = BuiltInRegistries.PARTICLE_TYPE.get(id);
        String fields = type == null ? "" : type.codec().keys(com.mojang.serialization.JsonOps.INSTANCE)
            .filter(com.google.gson.JsonElement::isJsonPrimitive).limit(12).map(com.google.gson.JsonElement::getAsString)
            .collect(java.util.stream.Collectors.joining(", "));
        var hint = new Label().setText(fields.isEmpty() ? Texts.component("srps.media.options") : Texts.component("srps.media.option_fields",fields));
        hint.textStyle(s -> s.adaptiveHeight(true));
        dialog.addContent(hint);
        var input = new TextField();
        input.setAnyString();
        input.layout(l -> l.widthPercent(100));
        input.setText(resource.options().isEmpty() ? "{}" : resource.options());
        dialog.addContent(input);
        var confirm = new Button().setText(Texts.component("srps.path_ability_node_settings.text_1"));
        confirm.setOnClick(e -> {
            if (e.button != 0) return;
            var candidate = new ResourceValue(id,input.getText());
            if (!valid(candidate)) { hint.setText(Texts.component("srps.media.invalid_options")); return; }
            select.accept(candidate);
            dialog.close();
        });
        var back = new Button().setText(Texts.component("srps.path_ability_canvas.text_18"));
        back.setOnClick(e -> { if (e.button == 0) dialog.close(); });
        dialog.addButton(back);
        dialog.addButton(confirm);
        PathUiSupport.decorateButtons(dialog);
        input.focus();
    }
    private static boolean valid(ResourceValue resource) {
        var player = Minecraft.getInstance().player;
        return player != null && NodeMediaPlayback.options(resource,player.blockPosition()) != null;
    }
}
