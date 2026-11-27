package net.luoshu.srps.neoforge.network;

import net.luoshu.srps.neoforge.item.PathAccessory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import top.theillusivec4.curios.common.inventory.CurioSlot;

public final class AccessoryPayloads {
    private AccessoryPayloads() {}
    public record Equip(int menu, int slot, int pathIndex, ResourceLocation path, ResourceLocation item) implements CustomPacketPayload {
        static final Type<Equip> TYPE = new Type<>(ResourceLocation.parse("srps:equip_accessory"));
        static final StreamCodec<RegistryFriendlyByteBuf, Equip> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Equip::menu, ByteBufCodecs.VAR_INT, Equip::slot, ByteBufCodecs.VAR_INT, Equip::pathIndex,
            ResourceLocation.STREAM_CODEC, Equip::path, ResourceLocation.STREAM_CODEC, Equip::item, Equip::new);
        public Type<Equip> type() { return TYPE; }
        public void apply(ServerPlayer player) {
            var primary = PathAccessory.primary(player);
            var current = player.containerMenu;
            if (current.containerId == menu && current.stillValid(player) && slot >= 0 && slot < current.slots.size()
                && pathSlot(current.getSlot(slot)) && current.getSlot(slot).getSlotIndex() == pathIndex
                && primary != null && primary.resourceId().equals(path))
                PathAccessory.choose(player,pathIndex,primary,item);
        }
    }
    public record Strength(ResourceLocation item, int value, boolean step) implements CustomPacketPayload {
        static final Type<Strength> TYPE = new Type<>(ResourceLocation.parse("srps:accessory_strength"));
        static final StreamCodec<RegistryFriendlyByteBuf, Strength> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, Strength::item, ByteBufCodecs.VAR_INT, Strength::value,
            ByteBufCodecs.BOOL, Strength::step, Strength::new);
        public Type<Strength> type() { return TYPE; }
    }
    public static boolean pathSlot(net.minecraft.world.inventory.Slot slot) {
        return slot instanceof CurioSlot curio && PathAccessory.SLOT.equals(curio.getIdentifier())
            && !curio.isCosmetic() && curio.isActiveState();
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("3");
        registrar.playToServer(Equip.TYPE, Equip.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        });
        registrar.playToServer(Strength.TYPE, Strength.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player && BuiltInRegistries.ITEM.get(packet.item) instanceof PathAccessory item) {
                int strength = packet.step ? item.progress(player).strength() + Integer.signum(packet.value) : packet.value;
                item.setStrength(player, strength);
            }
        });
    }
}
