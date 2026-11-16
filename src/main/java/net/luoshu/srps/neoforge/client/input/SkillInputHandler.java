package net.luoshu.srps.neoforge.client.input;

import net.luoshu.srps.neoforge.network.SkillActivationPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

public final class SkillInputHandler {
    private static boolean wasHeld;
    private static int heartbeat;
    private static LocalPlayer previousPlayer;

    private SkillInputHandler() {}

    public static void tick() {
        var minecraft = Minecraft.getInstance();
        while (ModKeyMappings.IMAGINARY_ENERGY_RELEASE.consumeClick()) {}
        if (minecraft.player != previousPlayer) {
            previousPlayer = minecraft.player;
            wasHeld = false;
            heartbeat = 0;
        }
        if (minecraft.player == null || minecraft.getConnection() == null) return;
        boolean held = ModKeyMappings.IMAGINARY_ENERGY_RELEASE.isDown() && minecraft.screen == null
            && minecraft.isWindowActive() && !minecraft.isPaused()
            && minecraft.player.isAlive() && !minecraft.player.isSpectator();
        if (held != wasHeld || held && ++heartbeat >= 10) {
            PacketDistributor.sendToServer(new SkillActivationPayload(held));
            wasHeld = held;
            heartbeat = 0;
        }
    }
}
