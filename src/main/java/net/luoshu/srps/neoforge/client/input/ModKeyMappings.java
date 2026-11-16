package net.luoshu.srps.neoforge.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

public final class ModKeyMappings {
    public static final KeyMapping OPEN = new KeyMapping(
        "key.srps.paths", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.srps");
    public static final KeyMapping IMAGINARY_ENERGY_RELEASE = new KeyMapping(
        "srps.key.imaginary_energy_release", KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.srps");

    private ModKeyMappings() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
        event.register(IMAGINARY_ENERGY_RELEASE);
    }
}
