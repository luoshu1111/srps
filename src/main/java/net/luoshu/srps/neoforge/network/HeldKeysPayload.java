package net.luoshu.srps.neoforge.network;

import java.util.*;
import net.luoshu.srps.neoforge.system.path.content.KeyHeldNode;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record HeldKeysPayload(BitSet keys) implements CustomPacketPayload {
    private static final int WIDTH = KeyHeldNode.LAST_KEY + 1;
    private static final Type<HeldKeysPayload> TYPE = new Type<>(ResourceLocation.parse("srps:held_keys"));
    private static final StreamCodec<RegistryFriendlyByteBuf,HeldKeysPayload> CODEC = StreamCodec.of(
        (buf, packet) -> buf.writeFixedBitSet(packet.keys, WIDTH), buf -> new HeldKeysPayload(buf.readFixedBitSet(WIDTH)));
    private record Sample(BitSet keys, int tick) {}
    private static final Map<ServerPlayer,Sample> SAMPLES = new WeakHashMap<>();

    @Override public Type<HeldKeysPayload> type() { return TYPE; }
    public static boolean held(Player player, int key) {
        if (!(player instanceof ServerPlayer server) || !server.isAlive() || server.isSpectator()
            || server.containerMenu != server.inventoryMenu) return false;
        var sample = SAMPLES.get(server);
        return sample != null && server.tickCount - sample.tick < 25 && sample.keys.get(key);
    }
    void accept(ServerPlayer player) {
        if (keys.isEmpty()) SAMPLES.remove(player);
        else SAMPLES.put(player,new Sample(keys,player.tickCount));
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) packet.accept(player);
        });
    }
}
