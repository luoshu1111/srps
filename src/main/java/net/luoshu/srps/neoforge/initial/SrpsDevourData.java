package net.luoshu.srps.neoforge.initial;

import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.*;

// 同步吞食类型和进度，供客户端播放动作与显示进度。
public final class SrpsDevourData {
    private static final DeferredRegister<AttachmentType<?>> TYPES=DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES,"srps");
    public static final Supplier<AttachmentType<Integer>> ACTIVITY=TYPES.register("devour_activity",() -> AttachmentType.builder(() -> 0).sync(ByteBufCodecs.VAR_INT).build());
    private SrpsDevourData() {}
    public static void register(IEventBus bus) {TYPES.register(bus);bus.addListener(SrpsDevourNetwork::register);}
}
