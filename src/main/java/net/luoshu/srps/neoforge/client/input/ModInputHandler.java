package net.luoshu.srps.neoforge.client.input;

import net.luoshu.srps.neoforge.system.path.general.command.PathCommands;
import net.minecraft.client.Minecraft;

public final class ModInputHandler {
    private ModInputHandler() {}

    public static void tick() {
        SkillInputHandler.tick();
        AbilityKeyInput.tick();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) return;
        while (ModKeyMappings.OPEN.consumeClick()) {
            if(net.luoshu.srps.neoforge.client.ui.InactivePathNotice.activate())continue;
            if (mc.screen == null) mc.getConnection().sendCommand(PathCommands.OPEN_UI);
        }
    }
}
