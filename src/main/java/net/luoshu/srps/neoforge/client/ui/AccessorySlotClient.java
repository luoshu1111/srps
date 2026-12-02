package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.mojang.blaze3d.systems.RenderSystem;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import java.util.*;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.network.AccessoryPayloads;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.Slot;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;


@EventBusSubscriber(modid = "srps", value = Dist.CLIENT)
public final class AccessorySlotClient {
    private static final int CELL = 18, GAP = 1, PAD = 4, COLUMNS = 3;
    private static final int WIDTH = PAD * 2 + COLUMNS * CELL + (COLUMNS - 1) * GAP;
    private static Skin skin;
    private static Slot anchor;
    private static int rows, totalRows, firstRow, left, top, pressed = -1;
    private static List<ItemStack> items = List.of();
    private static Map<?, ?> progress;
    private static List<ResourceLocation> selections = List.of();
    private static int slotCount;
    private static PathType displayPath;

    private AccessorySlotClient() {}

    static void prepareSkin() {
        if (skin != null) skin.ui.onRemoved();
        skin = new Skin();
    }

    private static final class Skin {
        final PathUiTheme theme = PathUiSkin.current();
        final UIElement panel = new UIElement().addClass("path-selector-popup").addClass("path-accessory-tray");
        final Button cell = new Button();
        final ModularUI ui;

        Skin() {
            cell.addClass("ability-square").addClass("path-accessory-socket");
            var root = new UIElement().addClass("path-themed").addChildren(panel,cell);
            PathVisuals.frame(panel,false,true);
            PathVisuals.frame(cell,false,true);
            ui = ModularUI.of(UI.of(root, PathUiSkin.stylesheets(), size -> size));
            ui.init(WIDTH, CELL);
        }
        void tray(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
            var style = panel.getStyle();
            style.backgroundTexture().draw(g,mx,my,x,y,w,h,0);
            style.overlayTexture().draw(g,mx,my,x+1,y+1,w-2,h-2,0);
            if (displayPath != null && displayPath.definition().palette().isPresent())
                PathVisuals.rect(g,x+w/2f-3,y+1,6,1,0xff000000 | displayPath.definition().palette().get().first());
        }
        void socket(GuiGraphics g, int x, int y, int mx, int my, boolean hovered, boolean selected) {
            var style = cell.getButtonStyle();
            var face = hovered ? style.hoverTexture() : style.baseTexture();
            face.draw(g,mx,my,x,y,CELL,CELL,0);
            cell.getStyle().overlayTexture().draw(g,mx,my,x+1,y+1,CELL-2,CELL-2,0);
            if (selected) PathVisuals.rect(g,x+6,y+CELL-2,6,1,theme.color("key_hint",0xFFD5B77B));
        }
        void emptyMark(GuiGraphics g, int x, int y, boolean hovered, boolean clearChoice) {
            int cx = x + CELL / 2, cy = y + CELL / 2;
            int color = theme.color("toolbar_icon", cell.text.getTextStyle().textColor());
            if (hovered) color = theme.color("action_icon_hover", color);
            if (clearChoice) {
                PathVisuals.line(g, cx-4, cy-4, cx+4, cy+4, .8f, color);
                PathVisuals.line(g, cx-4, cy+4, cx+4, cy-4, .8f, color);
            } else {
                PathVisuals.rect(g, cx-5, cy-1, 10, 2, color);
                PathVisuals.rect(g, cx-1, cy-5, 2, 10, color);
            }
        }
    }

    @SubscribeEvent public static void background(ContainerScreenEvent.Render.Background e) {
        var screen = e.getContainerScreen();
        boolean found = false, selectedVisible = false;
        for (var slot : screen.getMenu().slots) {
            if (!AccessoryPayloads.pathSlot(slot)) continue;
            if (!found) {
                found = true;
                if (skin == null || !skin.theme.equals(PathUiSkin.current())) prepareSkin();
                else if (skin.ui.getStyleEngine().requireCalculate()) skin.ui.init(WIDTH,CELL);
            }
            int x = screen.getGuiLeft() + slot.x - 1, y = screen.getGuiTop() + slot.y - 1;
            boolean hovered = inside(e.getMouseX(), e.getMouseY(), x, y, CELL, CELL);
            if (hovered && slot.getItem().getItem() instanceof PathAccessory item) AccessoryTooltip.hover(item, e.getMouseX(), e.getMouseY());
            skin.socket(e.getGuiGraphics(), x,y,e.getMouseX(),e.getMouseY(),hovered,slot.hasItem());
            if (!slot.hasItem()) skin.emptyMark(e.getGuiGraphics(), x, y, hovered, false);
            if (slot == anchor) {
                selectedVisible = true;
                layout(screen,x,y);
            }
        }
        if (found) RenderSystem.enableDepthTest();
        if (anchor != null && !selectedVisible) close();
    }

    private static int columns() { return Math.min(COLUMNS, items.size()+1); }
    private static int width() { return 2*PAD+columns()*(CELL+GAP)-GAP; }
    private static int height() { return 2 * PAD + rows * (CELL + GAP) - GAP; }
    private static void layout(AbstractContainerScreen<?> screen, int x, int y) {
        var player = Minecraft.getInstance().player;
        var current = player.getData(SrpsPathData.ACCESSORIES);
        var path = PathAccessory.primary(player);
        var equipped = PathAccessory.selections(player,path);
        int count = PathAccessory.slotCount(player);
        if (path != displayPath) {
            firstRow = 0;
            AccessoryTooltip.dismiss();
        }
        if (progress != current || path != displayPath || equipped != selections || count != slotCount) {
            selections = equipped;
            slotCount = count;
            var occupied = equipped.subList(0,Math.min(count,equipped.size()));
            displayPath = path;
            progress = current;
            items = current.keySet().stream().filter(id -> !occupied.contains(id)).sorted().map(BuiltInRegistries.ITEM::get)
                .filter(item -> item instanceof PathAccessory accessory && accessory.path == path)
                .map(item -> item.getDefaultInstance()).toList();
        }
        totalRows = Math.ceilDiv(items.size()+1, columns());
        int above = y - 3, below = screen.height - y - CELL - 3;
        int availableRows = (Math.max(above,below) - 2*PAD + GAP) / (CELL + GAP);
        rows = Math.clamp(totalRows,1,Math.max(1,availableRows));
        firstRow = Math.clamp(firstRow,0,totalRows-rows);
        left = Math.clamp(x - (width() - CELL) / 2, 0, Math.max(0, screen.width - width()));
        top = above >= height() ? above - height() : Math.clamp(y+CELL+3,0,Math.max(0,screen.height-height()));
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void draw(ScreenEvent.Render.Post e) {
        if (anchor == null || skin == null) return;
        int hovered = cellAt(e.getMouseX(),e.getMouseY()), start = firstRow*columns();
        var g = e.getGuiGraphics();
        g.pose().pushPose();
        try {
            g.pose().translate(0,0,320);
            skin.tray(g,left,top,width(),height(),e.getMouseX(),e.getMouseY());
            for (int i = 0; i < rows*columns() && start+i <= items.size(); i++) {
                int x = left+PAD+i%columns()*(CELL+GAP), y = top+PAD+i/columns()*(CELL+GAP);
                var stack = (long)start+i < items.size() ? items.get(start+i) : ItemStack.EMPTY;
                skin.socket(g,x,y,e.getMouseX(),e.getMouseY(),i == hovered,stack.isEmpty() && anchor.getItem().isEmpty());
                if (stack.isEmpty()) {
                    skin.emptyMark(g, x, y, i == hovered, true);
                } else {
                    g.renderItem(stack,x+1,y+1);
                    if (i == hovered) AccessoryTooltip.hover((PathAccessory)stack.getItem(), e.getMouseX(), e.getMouseY());
                }
            }
        } finally {
            g.pose().popPose();
            RenderSystem.enableDepthTest();
        }
    }

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && y >= top && x < left + width && y < top + height;
    }
    static boolean covers(double x, double y) {
        return anchor != null && inside(x, y, left, top, width(), height());
    }
    private static int cellAt(double x, double y) {
        if (!covers(x, y)) return -1;
        int dx = (int)x - left - PAD, dy = (int)y - top - PAD;
        if (dx < 0 || dy < 0 || dx >= width() - 2 * PAD || dy >= height() - 2 * PAD
            || dx % (CELL + GAP) >= CELL || dy % (CELL + GAP) >= CELL) return -1;
        return dy / (CELL + GAP) * columns() + dx / (CELL + GAP);
    }

    @SubscribeEvent public static void click(ScreenEvent.MouseButtonPressed.Pre e) {
        if (!(e.getScreen() instanceof AbstractContainerScreen<?> screen)) return;
        if (covers(e.getMouseX(),e.getMouseY())) {
            if (e.getButton() == 0) {
                int cell = cellAt(e.getMouseX(),e.getMouseY());
                long index = (long)firstRow*columns()+cell;
                if (cell >= 0 && index <= items.size() && displayPath != null && displayPath == PathAccessory.primary(Minecraft.getInstance().player)) {
                    var id = index == items.size() ? PathAccessory.EMPTY : ((PathAccessory)items.get((int)index).getItem()).id();
                    PacketDistributor.sendToServer(new AccessoryPayloads.Equip(screen.getMenu().containerId,
                        anchor.index,anchor.getSlotIndex(),displayPath.resourceId(),id));
                    UiSounds.click();
                }
            }
        } else {
            Slot hit = null;
            if (e.getButton() == 0) for (var slot : screen.getMenu().slots) {
                if (AccessoryPayloads.pathSlot(slot) && inside(e.getMouseX(),e.getMouseY(),
                    screen.getGuiLeft()+slot.x-1,screen.getGuiTop()+slot.y-1,CELL,CELL)) {
                    hit = slot;
                    break;
                }
            }
            if (hit == null && anchor == null) return;
            boolean same = hit == anchor;
            close();
            if (hit != null && !same) {
                anchor = hit;
                layout(screen,screen.getGuiLeft()+hit.x-1,screen.getGuiTop()+hit.y-1);
            }
        }
        pressed = e.getButton();
        e.setCanceled(true);
    }
    @SubscribeEvent public static void release(ScreenEvent.MouseButtonReleased.Pre e) {
        if (pressed != e.getButton()) return;
        pressed = -1;
        e.setCanceled(true);
    }
    @SubscribeEvent public static void drag(ScreenEvent.MouseDragged.Pre e) {
        if (anchor != null || pressed == e.getMouseButton()) e.setCanceled(true);
    }
    @SubscribeEvent public static void scroll(ScreenEvent.MouseScrolled.Pre e) {
        if (anchor == null) return;
        if (covers(e.getMouseX(), e.getMouseY()))
            firstRow = Math.clamp(firstRow - (int)Math.signum(e.getScrollDeltaY()), 0,
                totalRows - rows);
        e.setCanceled(true);
    }
    @SubscribeEvent public static void key(ScreenEvent.KeyPressed.Pre e) {
        if (anchor == null || AccessoryTooltip.controlKey(e.getKeyCode()) != 0) return;
        if (e.getKeyCode() == GLFW.GLFW_KEY_ESCAPE || Minecraft.getInstance().options.keyInventory.matches(e.getKeyCode(), e.getScanCode()))
            close();
        e.setCanceled(true);
    }
    private static void close() {
        anchor = null;
        firstRow = 0;
        AccessoryTooltip.dismiss();
    }
    @SubscribeEvent public static void closed(ScreenEvent.Closing e) {
        close();
        pressed = -1;
        progress = null;
        selections = List.of();
        displayPath = null;
        items = List.of();
    }
}
