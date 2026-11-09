package net.luoshu.srps.neoforge.path.general.talent;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.EnumMap;
import java.util.Map;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.minecraft.network.codec.StreamCodec;

// 独立保存各命途接口成长投入和已开放接口，兼容缺少该数据的旧存档。
public record PathInterfaceProgress(Map<PathType,Entry> paths) {
    public record Entry(int purchased,int unlocked) {
        public static final Entry EMPTY=new Entry(0,0);
        public static final Codec<Entry> CODEC=RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0,5000).optionalFieldOf("purchased",0).forGetter(Entry::purchased),
            Codec.intRange(0,5).optionalFieldOf("unlocked",0).forGetter(Entry::unlocked)
        ).apply(instance,Entry::new));
        public Entry {
            if(purchased<0 || purchased>5000 || unlocked<0 || unlocked>5)throw new IllegalArgumentException("接口成长数据无效");
        }
    }
    public static final PathInterfaceProgress EMPTY=new PathInterfaceProgress(Map.of());
    public static final Codec<PathInterfaceProgress> CODEC=Codec.unboundedMap(PathType.CODEC,Entry.CODEC)
        .xmap(PathInterfaceProgress::new,PathInterfaceProgress::paths);
    public static final StreamCodec<ByteBuf,PathInterfaceProgress> STREAM_CODEC=new StreamCodec<>() {
        @Override public PathInterfaceProgress decode(ByteBuf buffer) {
            var map=new EnumMap<PathType,Entry>(PathType.class);
            for(var path:PathType.values()) {
                var entry=new Entry(buffer.readInt(),buffer.readInt());
                if(!entry.equals(Entry.EMPTY))map.put(path,entry);
            }
            return new PathInterfaceProgress(map);
        }
        @Override public void encode(ByteBuf buffer,PathInterfaceProgress value) {
            for(var path:PathType.values()) {var entry=value.entry(path);buffer.writeInt(entry.purchased());buffer.writeInt(entry.unlocked());}
        }
    };
    public PathInterfaceProgress {paths=Map.copyOf(paths);}
    public Entry entry(PathType path) {return paths.getOrDefault(path,Entry.EMPTY);}
    public PathInterfaceProgress with(PathType path,Entry entry) {
        var map=new EnumMap<PathType,Entry>(PathType.class);map.putAll(paths);map.put(path,entry);return new PathInterfaceProgress(map);
    }
}
