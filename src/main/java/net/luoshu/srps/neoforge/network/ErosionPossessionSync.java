package net.luoshu.srps.neoforge.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// 托管位置由服务端单向同步，不复用玩家移动请求或传送确认序号。
public record ErosionPossessionSync(double x,double y,double z,float yaw,float pitch) implements CustomPacketPayload {
    public static final Type<ErosionPossessionSync> TYPE=new Type<>(ResourceLocation.parse("srps:erosion_possession"));
    public static final StreamCodec<RegistryFriendlyByteBuf,ErosionPossessionSync> CODEC=StreamCodec.composite(
        ByteBufCodecs.DOUBLE,ErosionPossessionSync::x,ByteBufCodecs.DOUBLE,ErosionPossessionSync::y,ByteBufCodecs.DOUBLE,ErosionPossessionSync::z,
        ByteBufCodecs.FLOAT,ErosionPossessionSync::yaw,ByteBufCodecs.FLOAT,ErosionPossessionSync::pitch,ErosionPossessionSync::new);
    public Type<? extends CustomPacketPayload> type() {return TYPE;}
    public ErosionPossessionSync interpolate(ErosionPossessionSync target,double amount) {
        return new ErosionPossessionSync(net.minecraft.util.Mth.lerp(amount,x,target.x),net.minecraft.util.Mth.lerp(amount,y,target.y),
            net.minecraft.util.Mth.lerp(amount,z,target.z),net.minecraft.util.Mth.rotLerp((float)amount,yaw,target.yaw),
            net.minecraft.util.Mth.lerp((float)amount,pitch,target.pitch));
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,CODEC,(payload,context) -> {
            var player=context.player();
            if(!net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion.terminal(player))return;
            net.luoshu.srps.neoforge.client.ErosionInput.receive(player,payload);
        });
    }
    public static void send(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player,new ErosionPossessionSync(player.getX(),player.getY(),player.getZ(),player.getYRot(),player.getXRot()));
    }
}
