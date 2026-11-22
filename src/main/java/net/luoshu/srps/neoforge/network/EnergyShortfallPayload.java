package net.luoshu.srps.neoforge.network;

import net.luoshu.srps.neoforge.client.hud.ImaginaryEnergyHud;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record EnergyShortfallPayload() implements CustomPacketPayload {
    private static final EnergyShortfallPayload INSTANCE = new EnergyShortfallPayload();
    private static final Type<EnergyShortfallPayload> TYPE = new Type<>(ResourceLocation.parse("srps:energy_shortfall"));

    @Override
    public Type<EnergyShortfallPayload> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, StreamCodec.unit(INSTANCE),
            (payload, context) -> ImaginaryEnergyHud.showShortfall(context.player().getId()));
    }

    public static void send(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, INSTANCE);
    }
}
