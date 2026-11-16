package net.luoshu.srps.neoforge.client;

import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.client.input.ModInputHandler;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class PathClientEvents {
    private PathClientEvents() {}
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        ModInputHandler.tick();
    }
}
