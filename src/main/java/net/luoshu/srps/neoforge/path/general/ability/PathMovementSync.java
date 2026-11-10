package net.luoshu.srps.neoforge.path.general.ability;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// 只向承托对象同步服务端批准的短期碰撞面。
public record PathMovementSync(double height,int ticks,int filters) implements CustomPacketPayload {
    public static final Type<PathMovementSync> TYPE=new Type<>(ResourceLocation.parse("srps:movement_support"));
    public static final StreamCodec<RegistryFriendlyByteBuf,PathMovementSync> CODEC=StreamCodec.composite(
        ByteBufCodecs.DOUBLE,PathMovementSync::height,ByteBufCodecs.VAR_INT,PathMovementSync::ticks,
        ByteBufCodecs.VAR_INT,PathMovementSync::filters,PathMovementSync::new);
    public Type<? extends CustomPacketPayload> type() {return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,CODEC,(payload,context) ->
            PathAbilityMovement.clientSupport(context.player(),payload.height(),payload.ticks(),payload.filters()));
    }
    public static void send(ServerPlayer player,double height,int ticks,int filters) {
        if(player.connection!=null)PacketDistributor.sendToPlayer(player,new PathMovementSync(height,ticks,filters));
    }
}
