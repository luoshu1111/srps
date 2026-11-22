package net.luoshu.srps.neoforge.client.hud;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

final class EnergyHudEditor extends Screen {
    private static final Component GUIDE = Texts.component("srps.energy_hud.edit_guide");
    private EnergyHudLayout layout = EnergyHudLayout.load();
    private EnergyHudLayout.Drag drag;

    EnergyHudEditor() {
        super(Texts.component("srps.energy_hud.edit"));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xAE454545);
        var bounds = layout.bounds(width, height);
        ImaginaryEnergyHud.draw(g, bounds);
        int color = ImaginaryEnergyHud.FILL;
        g.renderOutline(bounds.left() - 1, bounds.top() - 1, bounds.width() + 2, bounds.height() + 2, color);
        for (int x : new int[]{bounds.left(), bounds.right()}) {
            for (int y : new int[]{bounds.top(), bounds.bottom()}) {
                g.fill(x - 2, y - 2, x + 2, y + 2, color);
            }
        }
        var lines = font.split(GUIDE, Math.max(1, width - 24));
        int y = bounds.top() + bounds.height() / 2 >= height / 2 ? 8 : height - 8 - lines.size() * font.lineHeight;
        for (var line : lines) {
            g.drawCenteredString(font, line, width / 2, y, 0xFFF2F2F2);
            y += font.lineHeight;
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        drag = layout.bounds(width, height).beginDrag(x, y);
        if (drag == null) saveAndClose();
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (drag == null || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        layout = drag.update(layout, x, y, width, height);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        drag = null;
        return true;
    }

    @Override
    protected void init() {
        drag = null;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            saveAndClose();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    private void saveAndClose() {
        layout.save();
        onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
