package net.luoshu.srps.neoforge.network;

import net.luoshu.srps.neoforge.client.NodeMediaPlayback;
import net.luoshu.srps.neoforge.system.path.content.PlaceParticleNode.Settings;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record NodeParticlePayload(int source, ResourceKey<Level> dimension, List<Vec3> positions, Settings settings) implements CustomPacketPayload {
    private static final Type<NodeParticlePayload> TYPE = new Type<>(ResourceLocation.parse("srps:node_particles"));
    private static final StreamCodec<FriendlyByteBuf,Vec3> POINT = StreamCodec.of(FriendlyByteBuf::writeVec3,FriendlyByteBuf::readVec3);
    private static final StreamCodec<RegistryFriendlyByteBuf,NodeParticlePayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, NodeParticlePayload::source, ResourceKey.streamCodec(Registries.DIMENSION), NodeParticlePayload::dimension,
        POINT.apply(ByteBufCodecs.list(10)), NodeParticlePayload::positions,
        ByteBufCodecs.fromCodec(Settings.FIELDS.codec()), NodeParticlePayload::settings, NodeParticlePayload::new);
    @Override public Type<NodeParticlePayload> type() { return TYPE; }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("3").playToClient(TYPE, CODEC, (packet, context) -> {
            if (context.player().level().dimension().equals(packet.dimension)) NodeMediaPlayback.particles(packet.source,packet.settings, packet.positions);
        });
    }
}
