package net.luoshu.srps.neoforge.network;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityMovement;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record PathMovementSync(double height,int ticks,int filters) implements CustomPacketPayload {
    public static final Type<PathMovementSync> TYPE=new Type<>(ResourceLocation.parse("srps:movement_support"));
    public static final StreamCodec<RegistryFriendlyByteBuf,PathMovementSync> CODEC=StreamCodec.composite(
        ByteBufCodecs.DOUBLE,PathMovementSync::height,ByteBufCodecs.VAR_INT,PathMovementSync::ticks,
        ByteBufCodecs.VAR_INT,PathMovementSync::filters,PathMovementSync::new);
    public Type<? extends CustomPacketPayload> type() {return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("2");
        registrar.playToClient(Phase.TYPE,Phase.CODEC,(payload,context) -> {
            var entity=context.player().level().getEntity(payload.entityId());
            if(entity!=null)net.luoshu.srps.neoforge.system.path.content.PhasingEntities.client(entity,payload.ticks());
        });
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
        sendImpulse(player,new Impulse(impulse.x,impulse.y,impulse.z));
    }
    public static void sendImpulse(ServerPlayer player,Impulse impulse) {
        if(player.connection!=null && (impulse.replace() || new Vec3(impulse.x(),impulse.y(),impulse.z()).lengthSqr()>1e-16))
            PacketDistributor.sendToPlayer(player,impulse);
    }
    public static void sendPhase(net.minecraft.world.entity.Entity target,long ticks) {
        if(target instanceof ServerPlayer player && player.connection==null)return;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(target,new Phase(target.getId(),ticks));
    }
    public static void sendPhaseTo(ServerPlayer player,net.minecraft.world.entity.Entity target,long ticks) {
        if(player.connection!=null)PacketDistributor.sendToPlayer(player,new Phase(target.getId(),ticks));
    }
    public record Phase(int entityId,long ticks) implements CustomPacketPayload {
        public static final Type<Phase> TYPE=new Type<>(ResourceLocation.parse("srps:ignore_collision"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Phase> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,Phase::entityId,ByteBufCodecs.VAR_LONG,Phase::ticks,Phase::new);
        public Type<? extends CustomPacketPayload> type() {return TYPE;}
    }
    public record Impulse(double x,double y,double z,boolean replace) implements CustomPacketPayload {
        public static final Type<Impulse> TYPE=new Type<>(ResourceLocation.parse("srps:movement_impulse"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Impulse> CODEC=StreamCodec.composite(
            ByteBufCodecs.DOUBLE,Impulse::x,ByteBufCodecs.DOUBLE,Impulse::y,ByteBufCodecs.DOUBLE,Impulse::z,
            ByteBufCodecs.BOOL,Impulse::replace,Impulse::new);
        public Impulse(double x,double y,double z) {this(x,y,z,false);}
        public Impulse {
            if(!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z))
                throw Texts.error("srps.path_movement_sync.text_1");
        }
        public Type<? extends CustomPacketPayload> type() {return TYPE;}
        public Vec3 apply(Vec3 current) {
            return replace?new Vec3(x,y,z):current.add(x,y,z);
        }
        public Impulse then(Impulse next) {
            return next.replace()?next:new Impulse(x+next.x(),y+next.y(),z+next.z(),replace);
        }
    }
}
