package net.luoshu.srps.neoforge.network;

import net.luoshu.srps.neoforge.render.entity.ImaginaryEnergyRenderer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record EnergyHitPayload(ResourceKey<Level> dimension, Vec3 position) implements CustomPacketPayload {
    private static final Type<EnergyHitPayload> TYPE = new Type<>(ResourceLocation.parse("srps:energy_hit"));
    private static final StreamCodec<RegistryFriendlyByteBuf, EnergyHitPayload> CODEC = StreamCodec.of(
        (buf, hit) -> { buf.writeResourceKey(hit.dimension); buf.writeVec3(hit.position); },
        buf -> new EnergyHitPayload(buf.readResourceKey(Registries.DIMENSION), buf.readVec3()));

    @Override public Type<EnergyHitPayload> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (hit, context) -> {
            var level = context.player().level();
            if (level.dimension().equals(hit.dimension)) ImaginaryEnergyRenderer.showHit(level, hit.position);
        });
    }
}
