package net.luoshu.srps.neoforge.initial;

import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// 同步水面碰撞资格，供客户端预测与服务端使用同一碰撞规则。
public final class SrpsTraversalData {
    private static final DeferredRegister<AttachmentType<?>> TYPES=DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES,"srps");
    public static final Supplier<AttachmentType<Integer>> WATER_LEVEL=TYPES.register("water_walk_level",
        () -> AttachmentType.builder(() -> 0).sync(ByteBufCodecs.VAR_INT).build());
    private SrpsTraversalData() {}
    public static void register(IEventBus bus) {TYPES.register(bus);}
}
