package net.luoshu.srps.neoforge.path.general.talent;


import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.EnumMap;
import java.util.Map;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.minecraft.network.codec.StreamCodec;

// 保存逐命途时长分支的已购节点及其存档与同步编码。
public record PathTalentDurations(Map<PathType,Integer> purchased) {
    public static final PathTalentDurations EMPTY=new PathTalentDurations(Map.of());
    public static final Codec<PathTalentDurations> CODEC=Codec.unboundedMap(PathType.CODEC,Codec.intRange(0,9))
        .xmap(PathTalentDurations::new,PathTalentDurations::purchased);
    public static final StreamCodec<ByteBuf,PathTalentDurations> STREAM_CODEC=new StreamCodec<>() {
        @Override public PathTalentDurations decode(ByteBuf buffer) {
            var map=new EnumMap<PathType,Integer>(PathType.class);
            for(var path:PathType.values())map.put(path,buffer.readInt());
            return new PathTalentDurations(map);
        }
        @Override public void encode(ByteBuf buffer,PathTalentDurations value) {
            for(var path:PathType.values())buffer.writeInt(value.purchased.getOrDefault(path,0));
        }
    };
    public PathTalentDurations {
        purchased=Map.copyOf(purchased);
        if(purchased.values().stream().anyMatch(value -> value<0 || value>9))throw new IllegalArgumentException("时长节点数量无效");
    }
}
