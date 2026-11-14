package net.luoshu.srps.neoforge.network;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record ErosionDarknessSync(int ticks) implements CustomPacketPayload {
    public static final Type<ErosionDarknessSync> TYPE=new Type<>(ResourceLocation.parse("srps:erosion_darkness"));
    public static final StreamCodec<RegistryFriendlyByteBuf,ErosionDarknessSync> CODEC=StreamCodec.composite(ByteBufCodecs.VAR_INT,ErosionDarknessSync::ticks,ErosionDarknessSync::new);
    public ErosionDarknessSync {if(ticks<0 || ticks>60)throw Texts.error("srps.erosion_darkness_sync.text_1");}
    @Override public Type<? extends CustomPacketPayload> type() {return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,CODEC,(payload,context) ->
            net.luoshu.srps.neoforge.client.ErosionDarkness.show(context.player(),payload.ticks()));
    }
    public static void send(ServerPlayer player,int ticks) {
        if(player.connection!=null)PacketDistributor.sendToPlayer(player,new ErosionDarknessSync(ticks));
    }
}
