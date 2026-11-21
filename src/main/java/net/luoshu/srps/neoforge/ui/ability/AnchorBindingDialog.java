package net.luoshu.srps.neoforge.ui.ability;

import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.item.TeleportAnchorItem;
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
    private int selectedSlot;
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
        dialog.overlay.layout(l -> l.width(190).maxWidthPercent(94));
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
        var stacks = new HashMap<Integer, ItemStack>();
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.getCompound(i);
            stacks.put(entry.getInt("slot"), ItemStack.parseOptional(player.registryAccess(),entry.getCompound("stack")));
        }
        selectedSlot = -1;
        var status = new Label();
        status.setText(Texts.component(stacks.isEmpty() ? "srps.anchor.empty" : "srps.anchor.choose_slot"));
        status.setId("anchor-location");
        var bind = new Button().setText(Texts.component("srps.anchor.bind"));
        bind.setId("anchor-bind");
        bind.setActive(false);
        bind.addClass("preset-primary");
        bind.setOnClick(e -> {
            if (e.button != 0 || selectedSlot < 0) return;
            bind.setActive(false);
            var tag = message();
            tag.putInt("slot", selectedSlot);
            channel.sendMessage("anchor.bind",tag);
        });
        var contents = new UIElement().addClass("anchor-inventory");
        dialog.addContent(contents);
        var inventory = section("srps.anchor.inventory");
        for (int start = 9; start < 36; start += 9)
            inventory.addChild(row(start, 9, stacks, status, bind));
        contents.addChild(inventory);
        var equipment = new UIElement().addClass("anchor-equipment");
        var hotbar = section("srps.anchor.hotbar");
        hotbar.addChild(row(0, 9, stacks, status, bind));
        var offhand = section("srps.anchor.offhand");
        offhand.addChild(row(40, 1, stacks, status, bind));
        equipment.addChildren(hotbar, offhand);
        contents.addChild(equipment);
        if (stacks.keySet().stream().anyMatch(slot -> slot >= 36 && slot < 40)) {
            var armor = section("srps.anchor.armor");
            armor.addChild(row(36, 4, stacks, status, bind));
            contents.addChild(armor);
        }
        contents.addChild(status);
        dialog.addButton(bind);
        PathUiSupport.decorateButtons(dialog);
    }

    private UIElement section(String title) {
        var section = new UIElement().addClass("anchor-section");
        section.addChild(new Label().setText(Texts.component(title)));
        return section;
    }

    private UIElement row(int start, int count, Map<Integer, ItemStack> stacks, Label status, Button bind) {
        var row = new UIElement().addClass("anchor-row");
        for (int slot = start; slot < start + count; slot++) {
            var stack = stacks.get(slot);
            if (stack == null) {
                row.addChild(new UIElement().addClass("anchor-cell").addClass("anchor-empty-cell"));
                continue;
            }
            int index = slot;
            var location = location(index);
            var cell = new Button().setText(Component.empty());
            cell.setId("anchor-slot-" + index);
            cell.addClass("ability-square").addClass("anchor-cell");
            var icon = new UIElement().addClass("anchor-item");
            icon.style(s -> s.background(new ItemStackTexture(stack)));
            icon.setAllowHitTest(false);
            cell.addChild(icon);
            cell.style(s -> s.tooltips(stack.getHoverName(), location, TeleportAnchorItem.bindingStatus(stack)));
            Runnable select = () -> {
                if (selectedSlot >= 0) dialog.select("#anchor-slot-" + selectedSlot).forEach(old -> old.removeClass("selected-rule"));
                selectedSlot = index;
                cell.addClass("selected-rule");
                status.setText(location);
                bind.setActive(true);
            };
            cell.setOnClick(e -> { if (e.button == 0) select.run(); });
            if (current.isPresent() && current.get().equals(stack.get(TeleportAnchors.ID))) select.run();
            row.addChild(cell);
        }
        return row;
    }

    private static Component location(int slot) {
        if (slot < 9) return Texts.component("srps.anchor.hotbar_slot",slot + 1);
        if (slot < 36) return Texts.component("srps.anchor.inventory_slot",slot / 9,slot % 9 + 1);
        if (slot == 40) return Texts.component("srps.anchor.offhand");
        return Texts.component("srps.anchor.armor_slot",slot - 35);
    }
}
