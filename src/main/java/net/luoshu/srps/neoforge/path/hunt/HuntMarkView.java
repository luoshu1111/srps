package net.luoshu.srps.neoforge.path.hunt;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import java.util.*;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 追猎目标坐标仅在当前会话同步，不写入存档或实体发光状态。
// @EventBusSubscriber(modid="srps")
public record HuntMarkView(List<Mark> targets) {
    public record Mark(UUID id,double x,double y,double z,long expires) {}
    public static final HuntMarkView EMPTY=new HuntMarkView(List.of());
    public HuntMarkView {targets=List.copyOf(targets);}
    public static final StreamCodec<ByteBuf,HuntMarkView> STREAM_CODEC=new StreamCodec<>() {
        public HuntMarkView decode(ByteBuf buffer) {
            int size=buffer.readInt();
            if(size<0 || size>buffer.readableBytes()/48)throw new IllegalArgumentException("Invalid hunt marker count");
            var values=new ArrayList<Mark>(size);
            for(int i=0;i<size;i++)values.add(new Mark(new UUID(buffer.readLong(),buffer.readLong()),buffer.readDouble(),buffer.readDouble(),buffer.readDouble(),buffer.readLong()));
            return new HuntMarkView(values);
        }
        public void encode(ByteBuf buffer,HuntMarkView view) {
            buffer.writeInt(view.targets.size());
            for(var mark:view.targets) {buffer.writeLong(mark.id.getMostSignificantBits());buffer.writeLong(mark.id.getLeastSignificantBits());buffer.writeDouble(mark.x);buffer.writeDouble(mark.y);buffer.writeDouble(mark.z);buffer.writeLong(mark.expires);}
        }
    };
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        var values=new ArrayList<Mark>();
        for(var entry:HuntTalents.markedTargets(player).entrySet()) {
            var target=player.serverLevel().getEntity(entry.getKey());
            if(target!=null)values.add(new Mark(entry.getKey(),target.getX(),target.getY()+target.getBbHeight()*.8,target.getZ(),
                player.level().getGameTime()+entry.getValue()-net.luoshu.srps.neoforge.path.general.gameplay.PathRewards.time(player)));
        }
        if(values.isEmpty()) {if(!player.getData(SrpsPathData.HUNT_MARKS).targets.isEmpty())player.setData(SrpsPathData.HUNT_MARKS,EMPTY);return;}
        if(player.tickCount%4!=0)return;
        values.sort(Comparator.comparing(m -> m.id.toString()));
        var view=new HuntMarkView(values);
        if(!view.equals(player.getData(SrpsPathData.HUNT_MARKS)))player.setData(SrpsPathData.HUNT_MARKS,view);
    }
}
