package net.luoshu.srps.neoforge.client;

import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// 客户端按键仅发送请求，等级、消耗和冷却由服务端验证。
@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class PathClientEvents {
    private PathClientEvents() {}
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) return;
        while (PathClient.OPEN.consumeClick()) if (mc.screen == null) mc.getConnection().sendCommand("srps ui");
    }
}
