package net.luoshu.srps.neoforge.network;

import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile;
import net.luoshu.srps.neoforge.render.entity.ImaginaryEnergyRenderer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record EnergyBeamEndPayload(ResourceKey<Level> dimension, int owner, List<Vec3> turns, Vec3 end,
                                  Vec3 muzzle, Vec3 view, float width, float radius, int argb) implements CustomPacketPayload {
    private static final Type<EnergyBeamEndPayload> TYPE = new Type<>(ResourceLocation.parse("srps:energy_beam_end"));
    private static final int MAX_TURNS = 128;
    private static final StreamCodec<RegistryFriendlyByteBuf, EnergyBeamEndPayload> CODEC = StreamCodec.of(
        (buf, beam) -> {
            buf.writeResourceKey(beam.dimension);
            buf.writeVarInt(beam.owner);
            buf.writeCollection(beam.turns, FriendlyByteBuf::writeVec3);
            buf.writeVec3(beam.end);
            buf.writeVec3(beam.muzzle);
            buf.writeVec3(beam.view);
            buf.writeFloat(beam.width);
            buf.writeFloat(beam.radius);
            buf.writeInt(beam.argb);
        }, buf -> new EnergyBeamEndPayload(buf.readResourceKey(Registries.DIMENSION), buf.readVarInt(),
            buf.readCollection(FriendlyByteBuf.limitValue(ArrayList::new, MAX_TURNS), FriendlyByteBuf::readVec3),
            buf.readVec3(), buf.readVec3(), buf.readVec3(), buf.readFloat(), buf.readFloat(), buf.readInt()));

    @Override public Type<EnergyBeamEndPayload> type() { return TYPE; }

    public static void send(ServerPlayer owner, ImaginaryEnergyProjectile shot, Vec3 end) {
        var turns = shot.beamTurns();
        if (shot.tickCount > 2 || turns.isEmpty() || shot.cubeWidth() <= 0 || (shot.beamArgb() >>> 24) == 0) return;
        int count = Math.min(turns.size(), MAX_TURNS);
        var points = new ArrayList<Vec3>(count);
        for (int i = 0; i < count; i++)
            points.add(turns.get((int) ((long) i * (turns.size() - 1) / Math.max(1, count - 1))));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(owner, new EnergyBeamEndPayload(owner.level().dimension(),
            owner.getId(), points, end, shot.muzzleOffset(), shot.viewOffset(), shot.cubeWidth(), shot.beamRadius(), shot.beamArgb()));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (beam, context) -> {
            var level = context.player().level();
            if (level.dimension().equals(beam.dimension) && !beam.turns.isEmpty()) ImaginaryEnergyRenderer.showBeamEnd(level, beam);
        });
    }
}
