package net.luoshu.srps.neoforge.network;

import net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyRelease;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record SkillActivationPayload(boolean held) implements CustomPacketPayload {
    public static final Type<SkillActivationPayload> TYPE = new Type<>(ResourceLocation.parse("srps:imaginary_energy_release"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SkillActivationPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL, SkillActivationPayload::held, SkillActivationPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToServer(TYPE, CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) ImaginaryEnergyRelease.setHeld(player, payload.held());
        });
    }
}
