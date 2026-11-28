package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.Arrays;
import net.luoshu.srps.neoforge.client.ui.AccessoryTooltip;
import net.luoshu.srps.neoforge.client.ui.ReferencePageTooltip;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.item.PathReferencePage;
import net.luoshu.srps.neoforge.system.path.general.ability.PathReferencePreset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class ItemTooltipSweep extends ContainerScreen {
    private static final int WARMUP = 30, SAMPLES = 120;
    private static final int[] SLOTS = "page".equals(System.getProperty("srps.firstTooltip"))
        ? new int[]{2, 3, 0, 1, 4, 0, 0, 2} : new int[]{0, 1, 2, 3, 4, 0, 0, 2};
    private final long[] times = new long[SAMPLES];
    private final Label[] titles = new Label[4];
    private int frame = -5;
    private long start;
    private long tooltipStart, ready;

    ItemTooltipSweep(Minecraft mc) {
        super(ChestMenu.threeRows(0, mc.player.getInventory()), mc.player.getInventory(), Component.empty());
        menu.getSlot(0).set(PathAccessory.WIND_PLUME.get().getDefaultInstance());
        menu.getSlot(1).set(PathAccessory.STAR_RAIL_PASS.get().getDefaultInstance());
        var pages = mc.player.registryAccess().registryOrThrow(PathReferencePreset.REGISTRY).holders().limit(2).toList();
        for (int i = 0; i < 2; i++) menu.getSlot(2 + i).set(PathReferencePage.creativeStack(pages.get(i)));
        menu.getSlot(4).set(new ItemStack(Items.STONE));
    }

    void beginFrame() { start = System.nanoTime(); ready = 0; }
    void tooltipReady() { ready = System.nanoTime(); }

    boolean finished() { return frame == (WARMUP + SAMPLES) * (SLOTS.length / 2); }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (finished()) return;
        var slot = menu.getSlot(target());
        super.render(graphics, getGuiLeft() + slot.x + 8, getGuiTop() + slot.y + 8, partialTick);
    }

    @Override protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        tooltipStart = System.nanoTime();
        super.renderTooltip(graphics, mouseX, mouseY);
    }

    void endFrame() throws ReflectiveOperationException {
        long end = System.nanoTime();
        long elapsed = end - start;
        if (finished()) return;
        int index = target();
        var slot = menu.getSlot(index);
        if (getSlotUnderMouse() != slot) throw new AssertionError("sweep_missed_slot_" + index);
        if (frame < 0 || frame % (WARMUP + SAMPLES) < 3)
            com.mojang.logging.LogUtils.getLogger().info("Tooltip first frames: frame {} slot {} screen us {} tooltip us {} before custom us {}",
                frame, index, elapsed / 1000, (end - tooltipStart) / 1000, ready == 0 ? 0 : (ready - tooltipStart) / 1000);
        if (frame < 0) { frame++; return; }
        var stack = slot.getItem();
        if (stack.getItem() instanceof PathAccessory || stack.is(PathReferencePage.ITEM)) {
            var owner = stack.is(PathReferencePage.ITEM) ? ReferencePageTooltip.class : AccessoryTooltip.class;
            var title = (Label)AccessoryClientCheck.cardField(owner, "title");
            if (title == null || !title.getText().getString().equals(stack.getHoverName().getString()))
                throw new AssertionError("sweep_wrong_tooltip_" + index);
            if (titles[index] != null && title != titles[index]) throw new AssertionError("sweep_rebuilt_" + index);
            titles[index] = title;
            if (frame == 2 || frame == WARMUP + SAMPLES + 2) {
                var panel = (UIElement)AccessoryClientCheck.cardField(owner, "panel");
                var rims = panel.select(".item-tooltip-rim").toList();
                if (rims.size() != 1 || Math.abs(rims.getFirst().getSizeWidth() - panel.getSizeWidth()) > 1
                    || Math.abs(rims.getFirst().getSizeHeight() - panel.getSizeHeight()) > 1)
                    throw new AssertionError("sweep_rim_geometry_" + index);
                var mc = Minecraft.getInstance();
                Screenshot.grab(mc.gameDirectory, stack.is(PathReferencePage.ITEM) ? "sweep-page.png" : "sweep-accessory.png",
                    mc.getMainRenderTarget(), ignored -> {});
            }
        } else if (AccessoryClientCheck.cardField(AccessoryTooltip.class, "title") != null) {
            throw new AssertionError("sweep_accessory_obscures_vanilla");
        }
        int sample = frame % (WARMUP + SAMPLES) - WARMUP;
        if (sample >= 0) times[sample] = elapsed;
        if (sample == SAMPLES - 1) {
            Arrays.sort(times);
            var scenario = frame / (WARMUP + SAMPLES) == 3 ? "accessory_and_page" : switch (SLOTS[frame / (WARMUP + SAMPLES) * 2]) {
                case 0 -> "accessories";
                case 2 -> "reference_pages";
                default -> "vanilla_and_accessory";
            };
            com.mojang.logging.LogUtils.getLogger().info("Tooltip sweep {} screen CPU us: median {} p95 {} ({} frames)",
                scenario, times[SAMPLES / 2] / 1000, times[SAMPLES * 95 / 100] / 1000, SAMPLES);
        }
        frame++;
    }

    private int target() { return frame < 0 ? 5 : SLOTS[frame / (WARMUP + SAMPLES) * 2 + frame % 2]; }
}
