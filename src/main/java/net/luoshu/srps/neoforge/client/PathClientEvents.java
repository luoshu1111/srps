package net.luoshu.srps.neoforge.client;

import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class PathClientEvents {
    private PathClientEvents() {}
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) return;
        while (PathClient.OPEN.consumeClick()) if (mc.screen == null) mc.getConnection().sendCommand(net.luoshu.srps.neoforge.system.path.general.command.PathCommands.OPEN_UI);
    }
}
