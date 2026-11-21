package net.luoshu.srps.neoforge.ui.ability;

import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.data.*;
import java.util.*;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.luoshu.srps.neoforge.system.path.trailblaze.TeleportAnchors;
import net.luoshu.srps.neoforge.ui.common.PathUiLayers;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

final class AnchorBindingDialog {
    private final UIElement channel;
    private final Player player;
    private final Map<Integer,ItemStack> offered = new HashMap<>();
    private int request;
    private Consumer<UUID> selected;
    private Dialog dialog;
    private Optional<UUID> current = Optional.empty();

    AnchorBindingDialog(UIElement channel, Player player) {
        this.channel = channel;
        this.player = player;
        channel.onMessage("anchor.list", tag -> {
            if (!(player instanceof ServerPlayer)) return;
            offered.clear();
            request = tag.getInt("request");
            var entries = new ListTag();
            var inventory = player.getInventory();
            for (int slot=0; slot<inventory.getContainerSize(); slot++) {
                var stack = inventory.getItem(slot);
                if (!stack.is(SrpsBlocks.TELEPORT_ANCHOR.get().asItem())) continue;
                offered.put(slot,stack);
                var entry = new CompoundTag();
                entry.putInt("slot",slot);
                entry.put("stack",stack.save(player.registryAccess()));
                entries.add(entry);
            }
            var response = message();
            response.put("entries",entries);
            channel.sendMessage("anchor.choices", response);
        });
        channel.onMessage("anchor.bind", tag -> {
            if (!(player instanceof ServerPlayer server) || tag.getInt("request") != request) return;
            int slot = tag.getInt("slot");
            UUID id = TeleportAnchors.bind(server,slot,offered.get(slot));
            offered.clear();
            var response = message();
            if (id != null) response.putUUID("id",id);
            channel.sendMessage("anchor.bound",response);
        });
        channel.onMessage("anchor.choices", tag -> {
            if (matches(tag)) show(tag.getList("entries",Tag.TAG_COMPOUND));
        });
        channel.onMessage("anchor.bound", tag -> {
            if (!matches(tag)) return;
            if (tag.hasUUID("id")) {
                selected.accept(tag.getUUID("id"));
                dialog.close();
            } else {
                player.displayClientMessage(Texts.component("srps.anchor.inventory_changed"),true);
                channel.sendMessage("anchor.list",message());
            }
        });
    }

    private CompoundTag message() {
        var tag = new CompoundTag();
        tag.putInt("request",request);
        return tag;
    }

    private boolean matches(CompoundTag tag) {
        return player.level().isClientSide() && selected != null && request == tag.getInt("request");
    }

    void open(Optional<UUID> current, Consumer<UUID> selected) {
        if (!player.level().isClientSide()) return;
        if (dialog != null) dialog.close();
        request++;
        this.selected = selected;
        this.current = current;
        dialog = new Dialog().setTitle(Texts.resolve("srps.anchor.select"));
        dialog.setId("anchor-binding-dialog");
        dialog.addClass("path-confirm-dialog").addClass("path-picker-dialog");
        dialog.overlay.layout(l -> l.width(220).maxWidthPercent(94));
        dialog.style(s -> s.zIndex(PathUiLayers.DROPDOWN));
        dialog.setAutoClose(false).setClickOutsideClose(false);
        dialog.setOnClose(() -> { this.selected = null; dialog = null; });
        var cancel = new Button().setText(Texts.component("srps.path_ability_canvas.text_18"));
        cancel.setId("anchor-cancel");
        cancel.setOnClick(e -> { if (e.button == 0) dialog.close(); });
        dialog.addButton(cancel);
        dialog.addContent(new Label().setText(Texts.component("srps.anchor.loading")));
        PathVisuals.frame(dialog.overlay,false);
        dialog.show(channel.getModularUI().select("#ability-shell").findFirst().orElseThrow());
        channel.sendMessage("anchor.list",message());
    }

    private void show(ListTag entries) {
        dialog.contentContainer.clearAllChildren();
        dialog.buttonContainer.select("#anchor-bind").findFirst().ifPresent(UIElement::removeSelf);
        var preview = new UIElement().addClass("ability-square");
        preview.layout(l -> l.width(28).height(28));
        dialog.addContent(preview);
        int[] slot = {-1};
        var bind = new Button().setText(Texts.component("srps.anchor.bind"));
        bind.setId("anchor-bind");
        bind.setActive(false);
        bind.addClass("preset-primary");
        bind.setOnClick(e -> {
            if (e.button != 0 || slot[0] < 0) return;
            bind.setActive(false);
            var tag = message();
            tag.putInt("slot",slot[0]);
            channel.sendMessage("anchor.bind",tag);
        });
        if (entries.isEmpty()) dialog.addContent(new Label().setText(Texts.component("srps.anchor.empty")));
        else {
            var scroll = new ScrollerView();
            scroll.scrollerStyle(s -> s.mode(ScrollerMode.VERTICAL).horizontalScrollDisplay(ScrollDisplay.NEVER));
            scroll.layout(l -> l.widthPercent(100).height(Math.min(96, entries.size()*24)));
            scroll.viewPort.layout(l -> l.paddingAll(0));
            scroll.viewContainer.layout(l -> l.widthPercent(100));
            for (int i=0; i<entries.size(); i++) {
                var entry = entries.getCompound(i);
                var stack = ItemStack.parseOptional(player.registryAccess(),entry.getCompound("stack"));
                int index = entry.getInt("slot");
                var row = new Button().setText(Texts.component("srps.anchor.slot",index+1,stack.getHoverName()));
                row.setId("anchor-slot-"+index);
                var icon = new UIElement();
                icon.layout(l -> l.width(18).height(18));
                icon.style(s -> s.background(new ItemStackTexture(stack)));
                icon.setAllowHitTest(false);
                row.addChild(icon);
                row.layout(l -> l.widthPercent(100).height(24).flexShrink(0));
                Runnable select = () -> {
                    slot[0] = index;
                    scroll.select(".selected-rule").forEach(button -> button.removeClass("selected-rule"));
                    row.addClass("selected-rule");
                    preview.style(s -> s.background(new ItemStackTexture(stack)));
                    bind.setActive(true);
                };
                row.setOnClick(e -> { if (e.button == 0) select.run(); });
                if (current.isPresent() && current.get().equals(stack.get(TeleportAnchors.ID))) select.run();
                scroll.addScrollViewChild(row);
            }
            dialog.addContent(scroll);
        }
        dialog.addButton(bind);
        PathUiSupport.decorateButtons(dialog);
    }
}
