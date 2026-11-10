package net.luoshu.srps.neoforge.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.resources.ResourceLocation;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;

// 独立绘制玩家共享虚数能条。
public final class ImaginaryEnergyHud {
    private ImaginaryEnergyHud() {}
    public static void render(GuiGraphics graphics, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
            var state = PathData.get(mc.player);
            int x = 8, y = graphics.guiHeight() - 43;
            double ratio = state.maxImaginaryEnergy() <= 0 ? 0 : state.imaginaryEnergy() / state.maxImaginaryEnergy();
            graphics.fill(x + 18, y + 12, x + 18 + (int)(99 * ratio), y + 18, 0xFFFFCD38);
            graphics.blit(ResourceLocation.fromNamespaceAndPath("srps", "textures/hud/energy_bar.png"), x, y, 0, 0, 125, 30, 125, 30);
            graphics.drawString(mc.font, (int)state.imaginaryEnergy() + "/" + (int)state.maxImaginaryEnergy(), x + 27, y - 1, 0xFFE9C36A);
    }
}
