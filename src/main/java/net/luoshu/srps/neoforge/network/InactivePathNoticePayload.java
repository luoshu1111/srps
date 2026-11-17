package net.luoshu.srps.neoforge.network;

import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.client.ui.InactivePathNotice;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record InactivePathNoticePayload(PathType path) implements CustomPacketPayload {
    public static final Type<InactivePathNoticePayload> TYPE=new Type<>(ResourceLocation.parse("srps:inactive_path_notice"));
    public static final StreamCodec<RegistryFriendlyByteBuf,InactivePathNoticePayload> CODEC=StreamCodec.composite(
        ByteBufCodecs.fromCodec(PathType.CODEC),InactivePathNoticePayload::path,InactivePathNoticePayload::new);
    @Override public Type<? extends CustomPacketPayload> type() {return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,CODEC,(payload,context) -> InactivePathNotice.show(payload.path()));
    }
}
