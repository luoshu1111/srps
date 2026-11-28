package net.luoshu.srps.neoforge.network;

import java.util.Optional;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.skill.EnergyReleasePresets;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record EnergyPresetSelection(String name) implements CustomPacketPayload {
    private static final Type<EnergyPresetSelection> TYPE = new Type<>(ResourceLocation.parse("srps:select_energy_preset"));
    private static final StreamCodec<RegistryFriendlyByteBuf, EnergyPresetSelection> CODEC =
        StreamCodec.composite(ByteBufCodecs.stringUtf8(64), EnergyPresetSelection::name, EnergyPresetSelection::new);

    @Override public Type<EnergyPresetSelection> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToServer(TYPE, CODEC, (packet, context) -> {
            if (!(context.player() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) return;
            try {
                var target = player.getData(SrpsPathData.ENERGY_RELEASE_PRESETS).get(packet.name);
                EnergyReleasePresets.apply(player, target, Optional.empty());
                player.displayClientMessage(Texts.component("srps.path_ability_preset_u_i.text_7", Component.literal(target.name())), true);
            } catch (IllegalArgumentException invalid) {
                player.displayClientMessage(Texts.message(invalid), true);
            }
        });
    }
}
