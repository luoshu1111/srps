package net.luoshu.srps.neoforge.network;

import java.util.List;
import net.luoshu.srps.neoforge.client.BoxLandingGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import java.util.Collection;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record BoxPreviewSync(ResourceKey<Level> dimension,int projectileId, int flightTicks, List<BlockPos> cells) implements CustomPacketPayload {
    private static final Type<BoxPreviewSync> TYPE=new Type<>(ResourceLocation.parse("srps:box_landing_grid"));
    private static final StreamCodec<RegistryFriendlyByteBuf,BoxPreviewSync> CODEC=StreamCodec.composite(
        ResourceKey.streamCodec(Registries.DIMENSION),BoxPreviewSync::dimension,
        ByteBufCodecs.VAR_INT,BoxPreviewSync::projectileId,
        ByteBufCodecs.VAR_INT,BoxPreviewSync::flightTicks,
        BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list()),BoxPreviewSync::cells,BoxPreviewSync::new);

    @Override public Type<BoxPreviewSync> type() {return TYPE;}

    public static void send(ServerPlayer player,int projectileId,int flightTicks,Collection<BlockPos> cells) {
        if(player.connection!=null && !player.hasDisconnected())PacketDistributor.sendToPlayer(player,
            new BoxPreviewSync(player.level().dimension(),projectileId,flightTicks,List.copyOf(cells)));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(TYPE,CODEC,(payload,context) -> {
            var level=context.player().level();
            if(payload.dimension().equals(level.dimension()))BoxLandingGrid.show(level,payload.projectileId(),payload.flightTicks(),payload.cells());
        });
    }
}
