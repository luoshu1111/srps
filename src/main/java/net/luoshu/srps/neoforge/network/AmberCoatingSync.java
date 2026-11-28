package net.luoshu.srps.neoforge.network;

import java.util.List;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCoating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record AmberCoatingSync(ResourceKey<Level> dimension, int tier, long expires, List<Integer> entities,
                               List<BlockPos> blocks) implements CustomPacketPayload {
    public static final int LIMIT = 4096;
    private static final Type<AmberCoatingSync> TYPE = new Type<>(ResourceLocation.parse("srps:amber_coating"));
    private static final StreamCodec<RegistryFriendlyByteBuf, AmberCoatingSync> CODEC = StreamCodec.composite(
        ResourceKey.streamCodec(Registries.DIMENSION), AmberCoatingSync::dimension,
        ByteBufCodecs.VAR_INT, AmberCoatingSync::tier, ByteBufCodecs.VAR_LONG, AmberCoatingSync::expires,
        ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(LIMIT)), AmberCoatingSync::entities,
        BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(LIMIT)), AmberCoatingSync::blocks, AmberCoatingSync::new);

    @Override public Type<AmberCoatingSync> type() {return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(TYPE, CODEC, (payload, context) -> {
            var level = context.player().level();
            if (level.dimension().equals(payload.dimension()) && payload.tier() >= 1 && payload.tier() <= 8)
                AmberCoating.receive(level, payload);
        });
    }
}
