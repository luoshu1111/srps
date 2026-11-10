package net.luoshu.srps.neoforge.path.general.ability;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// 同步批准的短期承托面与增量运动，保留客户端原版物理。
public record PathMovementSync(double height,int ticks,int filters) implements CustomPacketPayload {
    public static final Type<PathMovementSync> TYPE=new Type<>(ResourceLocation.parse("srps:movement_support"));
    public static final StreamCodec<RegistryFriendlyByteBuf,PathMovementSync> CODEC=StreamCodec.composite(
        ByteBufCodecs.DOUBLE,PathMovementSync::height,ByteBufCodecs.VAR_INT,PathMovementSync::ticks,
        ByteBufCodecs.VAR_INT,PathMovementSync::filters,PathMovementSync::new);
    public Type<? extends CustomPacketPayload> type() {return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("1");
        registrar.playToClient(TYPE,CODEC,(payload,context) ->
            PathAbilityMovement.clientSupport(context.player(),payload.height(),payload.ticks(),payload.filters()));
        registrar.playToClient(Impulse.TYPE,Impulse.CODEC,(payload,context) -> {
            var player=context.player();
            player.setDeltaMovement(payload.apply(player.getDeltaMovement()));
        });
    }
    public static void send(ServerPlayer player,double height,int ticks,int filters) {
        if(player.connection!=null)PacketDistributor.sendToPlayer(player,new PathMovementSync(height,ticks,filters));
    }
    public static void sendImpulse(ServerPlayer player,Vec3 impulse) {
        if(player.connection!=null && impulse.lengthSqr()>1e-16)
            PacketDistributor.sendToPlayer(player,new Impulse(impulse.x,impulse.y,impulse.z));
    }
    public record Impulse(double x,double y,double z) implements CustomPacketPayload {
        public static final Type<Impulse> TYPE=new Type<>(ResourceLocation.parse("srps:movement_impulse"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Impulse> CODEC=StreamCodec.composite(
            ByteBufCodecs.DOUBLE,Impulse::x,ByteBufCodecs.DOUBLE,Impulse::y,ByteBufCodecs.DOUBLE,Impulse::z,Impulse::new);
        public Impulse {
            if(!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || x*x+y*y+z*z>.250001*.250001)
                throw new IllegalArgumentException("运动增量超出预算");
        }
        public Type<? extends CustomPacketPayload> type() {return TYPE;}
        public Vec3 apply(Vec3 current) {
            var next=current.add(x,y,z);double limit=Math.max(2,current.length());
            return next.lengthSqr()>limit*limit?next.normalize().scale(limit):next;
        }
    }
}
