package net.luoshu.srps.neoforge.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import net.luoshu.srps.neoforge.client.ui.PathUiSkin;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

public final class ImaginaryEnergyHud {
    static final int FILL = 0xFF747BBA;
    private static final ResourceLocation TRIM = ResourceLocation.parse("srps:textures/ui/energy_gauge_trim.png");
    private static final FillAnimation ANIMATION = new FillAnimation();
    private static final int SHORTFALL_MILLIS = 300;
    private static int shortfallPlayer;
    private static long shortfallStarted = -SHORTFALL_MILLIS;
    private static int previousEnergy = -1, previousCapacity = -1;
    private static Component readout = Component.empty();

    private ImaginaryEnergyHud() {}

    public static void showShortfall(int playerId) {
        shortfallPlayer = playerId;
        shortfallStarted = Util.getMillis();
    }

    static double shortfallLift(long elapsed) {
        if (elapsed < 0 || elapsed >= SHORTFALL_MILLIS) return 0;
        return (1 - Math.cos(4 * Math.PI * elapsed / SHORTFALL_MILLIS)) * 0.5;
    }

    public static void installEditorButton(UIElement shell) {
        var button = new Button();
        button.removeChild(button.text);
        button.setId("energy-hud-edit");
        button.addClass("path-icon-action").addClass("path-return-action").addClass("transition-with-text");
        button.style(s -> s.tooltips(Texts.component("srps.energy_hud.edit")));
        PathVisuals.actionIcon(button, "energy_hud", () -> 0);
        PathVisuals.button(button);
        button.setOnClick(event -> {
            if (event.button == GLFW.GLFW_MOUSE_BUTTON_LEFT) Minecraft.getInstance().pushGuiLayer(new EnergyHudEditor());
        });
        shell.addChild(button);
    }

    public static void render(GuiGraphics graphics, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator() || mc.screen instanceof EnergyHudEditor) return;
        draw(graphics, EnergyHudLayout.load().bounds(graphics.guiWidth(), graphics.guiHeight()));
    }

    static void draw(GuiGraphics g, EnergyHudLayout.Bounds bounds) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var state = PathData.get(mc.player);
        double energy = state.imaginaryEnergy(), capacity = state.maxImaginaryEnergy();
        double ratio = capacity > 0 ? Math.clamp(energy / capacity, 0, 1) : 0;
        long now = Util.getMillis();
        boolean reducedMotion = PathUiSkin.reducedMotion();
        double shown = ANIMATION.sample(mc.player.getId(), ratio, now, reducedMotion);
        long elapsed = now - shortfallStarted;
        boolean warn = mc.player.getId() == shortfallPlayer && elapsed >= 0 && elapsed < SHORTFALL_MILLIS
            && !(mc.screen instanceof EnergyHudEditor);
        double lift = warn && !reducedMotion ? Math.min(3 * bounds.scale(), EnergyHudLayout.MARGIN) * shortfallLift(elapsed) : 0;
        Component amount = amount((int) energy, (int) capacity);

        g.pose().pushPose();
        g.pose().translate(bounds.left(), bounds.top() - lift, 0);
        g.pose().scale(bounds.scale(), bounds.scale(), 1);
        int width = EnergyHudLayout.WIDTH, height = EnergyHudLayout.HEIGHT;
        if (warn) {
            g.flush();
            g.setColor(1, 0.28f, 0.28f, 1);
        }
        g.fillGradient(1, 1, width - 1, height - 1, 0xFF283044, 0xFF171E2D);
        if (shown > 0) {
            g.pose().pushPose();
            g.pose().translate(2, 0, 0);
            g.pose().scale((float) shown, 1, 1);
            g.fillGradient(0, 2, width - 4, height - 2, FILL, 0xFF394267);
            g.fill(0, 2, width - 4, 3, 0xFF8EAFD5);
            g.pose().popPose();
        }
        g.flush();
        RenderSystem.enableBlend();
        if (warn) g.setColor(1, 0.38f, 0.38f, 1);
        else g.setColor(0xAF / 255f, 0xEF / 255f, 0xF6 / 255f, 1);
        g.blit(TRIM, 0, 0, width, height, 0, 0, 384, 48, 384, 48);
        g.setColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
        int digits = mc.font.width(amount);
        float scale = Math.min(1f, (width - 12f) / Math.max(1, digits));
        g.pose().translate(Math.round((width - digits * scale) / 2), Math.round((height - 8 * scale) / 2), 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(mc.font, amount, 0, 0, warn ? 0xFFFFADAD : 0xFFE6F1F7, true);
        g.pose().popPose();
    }

    private static Component amount(int energy, int capacity) {
        if (previousEnergy != energy || previousCapacity != capacity) {
            previousEnergy = energy;
            previousCapacity = capacity;
            readout = Texts.component("srps.energy_hud.amount", energy, capacity);
        }
        return readout;
    }

    static final class FillAnimation {
        private int owner;
        private double start, target;
        private long changedAt, lastFrame = -1;

        double sample(int playerId, double ratio, long now, boolean reducedMotion) {
            if (lastFrame < 0 || owner != playerId || now - lastFrame > 500 || reducedMotion) {
                owner = playerId;
                start = target = ratio;
                changedAt = now;
            }
            lastFrame = now;
            double t = Math.clamp((now - changedAt) / 120.0, 0, 1);
            double shown = t == 1 ? target : start + (target - start) * t * t * (3 - 2 * t);
            if (ratio != target) {
                start = shown;
                target = ratio;
                changedAt = now;
            }
            return shown;
        }
    }
}
