package net.luoshu.srps.neoforge.initial;

import net.luoshu.srps.neoforge.path.voracity.VoracityExclusiveTalents;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// 吞食网络只传持续按键，目标和进度由服务端重新计算。
public final class SrpsDevourNetwork {
    private SrpsDevourNetwork() {}
    public record Hold(boolean held) implements CustomPacketPayload {
        public static final Type<Hold> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("srps","devour_hold"));
        public static final StreamCodec<io.netty.buffer.ByteBuf,Hold> CODEC=ByteBufCodecs.BOOL.map(Hold::new,Hold::held);
        @Override public Type<Hold> type() {return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Hold.TYPE,Hold.CODEC,(payload,context) -> {
            if(context.player() instanceof ServerPlayer player)VoracityExclusiveTalents.hold(player,payload.held());
        });
    }
}
