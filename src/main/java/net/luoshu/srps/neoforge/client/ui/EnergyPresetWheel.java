package net.luoshu.srps.neoforge.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.luoshu.srps.neoforge.client.input.ModKeyMappings;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.network.EnergyPresetSelection;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.skill.EnergyReleasePresets;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

public final class EnergyPresetWheel extends Screen {
    private static final float SECTOR = 360F / EnergyReleasePresets.LIMIT;
    private static final float INNER = 25, OUTER = 72;
    private final LocalPlayer owner;
    private final EnergyReleasePresets presets;
    private final List<List<Vector2f>> icons;
    private final long opened = Util.getMillis();
    private long closing = -1;
    private float closeOpacity;
    private int confirmed = -1;

    public EnergyPresetWheel(LocalPlayer player) {
        super(Texts.component("srps.energy_preset.title"));
        owner = player;
        presets = player.getData(SrpsPathData.ENERGY_RELEASE_PRESETS);
        icons = presets.entries().stream().map(entry -> EnergyReleaseTrajectory.iconPath(entry.settings())).toList();
    }

    @Override public boolean isPauseScreen() { return false; }

    private float scale() {
        return Math.clamp(Math.min(width / 164F, height / 184F), 0.1F, 1F);
    }

    private int selection(double mouseX, double mouseY) {
        double dx = (mouseX - width / 2F) / scale(), dy = (mouseY - height / 2F) / scale();
        if (dx * dx + dy * dy < INNER * INNER) return -1;
        double degrees = (Math.toDegrees(Math.atan2(dy, dx)) + 450 + SECTOR / 2) % 360;
        int index = (int)(degrees / SECTOR);
        return index < presets.entries().size() ? index : -1;
    }

    private boolean available() {
        return minecraft.player == owner && minecraft.getConnection() != null && minecraft.isWindowActive()
            && owner.isAlive() && !owner.isSpectator() && owner.getData(SrpsPathData.ENERGY_RELEASE_PRESETS) == presets;
    }

    private void releaseAtPointer() {
        var window = minecraft.getWindow();
        release(minecraft.mouseHandler.xpos() * width / window.getScreenWidth(),
            minecraft.mouseHandler.ypos() * height / window.getScreenHeight());
    }

    private void release(double mouseX, double mouseY) {
        if (closing >= 0) return;
        if (!available()) { onClose(); return; }
        confirmed = selection(mouseX, mouseY);
        if (confirmed >= 0) PacketDistributor.sendToServer(new EnergyPresetSelection(presets.entries().get(confirmed).name()));
        closeOpacity = opacity();
        closing = Util.getMillis();
        if (PathUiSkin.reducedMotion()) onClose();
    }

    @Override public boolean keyReleased(int key, int scan, int modifiers) {
        if (ModKeyMappings.IMAGINARY_ENERGY_RELEASE.matches(key, scan)
            || (key == GLFW.GLFW_KEY_LEFT_ALT || key == GLFW.GLFW_KEY_RIGHT_ALT) && !hasAltDown()) {
            releaseAtPointer();
            return true;
        }
        return super.keyReleased(key, scan, modifiers);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (!ModKeyMappings.IMAGINARY_ENERGY_RELEASE.matchesMouse(button)) return super.mouseReleased(x, y, button);
        release(x, y);
        return true;
    }

    @Override public void tick() {
        if (!available() || closing >= 0 && opacity() == 0) {
            onClose();
            return;
        }
        if (closing >= 0) return;
        var key = ModKeyMappings.IMAGINARY_ENERGY_RELEASE.getKey();
        long window = minecraft.getWindow().getWindow();
        boolean released = switch (key.getType()) {
            case KEYSYM -> !InputConstants.isKeyDown(window, key.getValue());
            case MOUSE -> GLFW.glfwGetMouseButton(window, key.getValue()) != GLFW.GLFW_PRESS;
            case SCANCODE -> false;
        };
        if (released || !hasAltDown()) releaseAtPointer();
    }

    private float opacity() {
        if (PathUiSkin.reducedMotion()) return closing < 0 ? 1 : 0;
        long now = Util.getMillis();
        float t = closing < 0 ? Math.clamp((now - opened) / 160F, 0F, 1F)
            : Math.clamp(1F - (now - closing) / 110F, 0F, 1F);
        return t * t * (3 - 2 * t) * (closing < 0 ? 1 : closeOpacity);
    }

    private static int tint(int rgb, float alpha) {
        return (Math.round(alpha * 255) << 24) | (rgb & 0xFFFFFF);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float fade = opacity();
        if (fade < 0.02F) return;
        int hover = closing < 0 ? selection(mouseX, mouseY) : confirmed;
        var theme = PathUiSkin.current();
        int surface = theme.color("wheel_surface", 0x101821);
        int highlight = theme.color("wheel_hover", 0x354451);
        int edge = theme.color("port", 0x536B7D);
        int accent = theme.color("port_selected", 0xD5B77B);
        int text = theme.color("wire_normal", 0xE4EFF5);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(width / 2F, height / 2F, 0);
        float zoom = scale() * (0.92F + 0.08F * fade);
        pose.scale(zoom, zoom, 1);
        PathVisuals.annularSector(graphics, 0, INNER - 2, 0, 360, tint(surface, fade * 0.95F));
        for (int i = 0; i < EnergyReleasePresets.LIMIT; i++) {
            float angle = -90 + i * SECTOR;
            float start = angle - SECTOR / 2 + 1;
            boolean filled = i < icons.size(), selected = hover == i;
            PathVisuals.annularSector(graphics, INNER, OUTER, start, SECTOR - 2,
                tint(selected ? highlight : surface, fade * (filled ? 0.96F : 0.52F)));
            PathVisuals.arc(graphics, 0, 0, OUTER, start, SECTOR - 2, selected ? 1.15F : 0.55F,
                tint(selected ? accent : edge, fade * (filled ? 1 : 0.48F)));
            if (filled) {
                double direction = Math.toRadians(angle);
                float radius = (INNER + OUTER) / 2;
                drawIcon(graphics, i, (float)Math.cos(direction) * radius, (float)Math.sin(direction) * radius, fade, edge);
            }
        }
        PathVisuals.arc(graphics, 0, 0, INNER - 2, 0, 360, 0.6F, tint(hover >= 0 ? accent : edge, fade));
        graphics.flush();
        if (hover >= 0) drawIcon(graphics, hover, 0, 0, fade, edge);
        else {
            var label = Texts.component("srps.path_ability_preset_u_i.text_22");
            graphics.drawString(font, label, -font.width(label) / 2, -4, tint(text, fade), false);
        }
        var caption = hover >= 0 ? Component.literal(presets.entries().get(hover).name())
            : Texts.component(presets.entries().isEmpty() ? "srps.energy_preset.empty" : "srps.energy_preset.choose");
        int maxWidth = Math.max(40, (int)((width - 12) / zoom));
        var lines = font.split(caption, maxWidth);
        int y = (int)OUTER + 5;
        for (var line : lines) {
            int half = (font.width(line) + 1) / 2;
            graphics.fill(-half - 4, y - 2, half + 4, y + font.lineHeight + 1, tint(surface, fade * 0.95F));
            graphics.drawString(font, line, -half, y, tint(text, fade), false);
            y += font.lineHeight;
        }
        pose.popPose();
    }

    private void drawIcon(GuiGraphics graphics, int index, float x, float y, float fade, int edge) {
        var points = icons.get(index);
        int argb = presets.entries().get(index).settings().beamArgb();
        int beam = tint(argb, fade * ((argb >>> 24) / 255F));
        for (int pass = 0; pass < 2; pass++) {
            int color = pass == 0 ? tint(edge, fade) : beam;
            for (int i = 1; i < points.size(); i++) {
                var from = points.get(i - 1);
                var to = points.get(i);
                PathVisuals.line(graphics, x + from.x * 23, y + from.y * 23, x + to.x * 23, y + to.y * 23,
                    pass == 0 ? 1.55F : 0.95F, color);
            }
        }
    }
}
