package net.luoshu.srps.neoforge.network;

import net.luoshu.srps.neoforge.client.NodeMediaPlayback;
import net.luoshu.srps.neoforge.system.path.content.PlayMusicNode.Settings;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record NodeMusicPayload(int source, ResourceKey<Level> dimension, Vec3 position, Settings settings) implements CustomPacketPayload {
    private static final Type<NodeMusicPayload> TYPE = new Type<>(ResourceLocation.parse("srps:node_music"));
    private static final StreamCodec<RegistryFriendlyByteBuf,NodeMusicPayload> CODEC =
        StreamCodec.composite(ByteBufCodecs.VAR_INT, NodeMusicPayload::source,
            ResourceKey.streamCodec(Registries.DIMENSION), NodeMusicPayload::dimension,
            StreamCodec.of(FriendlyByteBuf::writeVec3,FriendlyByteBuf::readVec3), NodeMusicPayload::position,
            ByteBufCodecs.fromCodec(Settings.FIELDS.codec()), NodeMusicPayload::settings, NodeMusicPayload::new);
    @Override public Type<NodeMusicPayload> type() { return TYPE; }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(TYPE, CODEC, (packet, context) -> {
            if (context.player().level().dimension().equals(packet.dimension)) NodeMediaPlayback.music(packet.source,packet.settings,packet.position);
        });
    }
}
