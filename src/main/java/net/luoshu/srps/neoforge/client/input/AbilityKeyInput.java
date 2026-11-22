package net.luoshu.srps.neoforge.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import net.luoshu.srps.neoforge.item.PathReferencePage;
import net.luoshu.srps.neoforge.network.HeldKeysPayload;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.content.KeyHeldNode;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

public final class AbilityKeyInput {
    private static final BitSet bound = new BitSet();
    private static BitSet previous = new BitSet();
    private static LocalPlayer owner;
    private static int lastScan;
    private AbilityKeyInput() {}

    private static void collect(PathAbilityDesign.Graph graph, List<PathAbilityRule> rules) {
        for (var node : graph.nodes()) {
            if (node.kind().definition() instanceof KeyHeldNode key) bound.set(key.parameters(node));
        }
        for (var rule : rules) for (var condition : rule.modifiers()) {
            if (condition.kind().definition() instanceof KeyHeldNode key) bound.set(key.parameters(condition.node()));
        }
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        boolean changed = owner != player;
        if (changed) {
            owner = player;
            bound.clear();
            previous.clear();
        }
        if (player == null || mc.getConnection() == null) return;
        boolean refresh = changed || player.tickCount - lastScan >= 10;
        if (refresh) {
            lastScan = player.tickCount;
            bound.clear();
            PathData.get(player).selection().primary().ifPresent(path -> collect(PathAbilityCircuits.graph(player, path),
                player.getData(SrpsPathData.ABILITY_SOURCES).rules(path)));
            var inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                var page = PathReferencePage.chargedContent(inventory.getItem(slot));
                if (page == null) continue;
                var preset = page.preset().resolve(player.registryAccess());
                if (preset != null) collect(preset.snapshot.graph(), preset.snapshot.rules());
            }
        }
        sync(mc, refresh);
    }

    public static void changed(int key) {
        var mc = Minecraft.getInstance();
        if (key >= 0 && bound.get(key) && mc.player != null && mc.player == owner && mc.getConnection() != null)
            sync(mc, false);
    }

    public static boolean down(long window, int code) {
        return KeyHeldNode.isMouse(code) ? org.lwjgl.glfw.GLFW.glfwGetMouseButton(window,code) == InputConstants.PRESS
            : InputConstants.isKeyDown(window,code);
    }

    private static void sync(Minecraft mc, boolean heartbeat) {
        var player = mc.player;
        var held = new BitSet();
        if (mc.screen == null && mc.isWindowActive() && !mc.isPaused() && player.isAlive() && !player.isSpectator()) {
            for (int key = bound.nextSetBit(0); key >= 0; key = bound.nextSetBit(key + 1))
                if (down(mc.getWindow().getWindow(), key)) held.set(key);
        }
        if (!held.equals(previous) || !held.isEmpty() && heartbeat) {
            PacketDistributor.sendToServer(new HeldKeysPayload(held));
            previous = held;
        }
    }
}
