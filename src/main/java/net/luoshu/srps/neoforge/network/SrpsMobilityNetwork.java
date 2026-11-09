package net.luoshu.srps.neoforge.network;

import net.luoshu.srps.neoforge.path.trailblaze.TrailblazeMobilityTalents;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// 移动技能只同步按键意图，效果、次数和能耗由服务端校验。
public final class SrpsMobilityNetwork {
    private SrpsMobilityNetwork() {}
    public record Input(boolean climb,boolean dash) implements CustomPacketPayload {
        public static final Type<Input> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("srps","mobility_input"));
        public static final StreamCodec<io.netty.buffer.ByteBuf,Input> CODEC=StreamCodec.composite(
            ByteBufCodecs.BOOL,Input::climb,ByteBufCodecs.BOOL,Input::dash,Input::new);
        @Override public Type<Input> type() {return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Input.TYPE,Input.CODEC,(payload,context) -> {
            if(context.player() instanceof ServerPlayer p)TrailblazeMobilityTalents.input(p,payload.climb(),payload.dash());
        });
    }
}
