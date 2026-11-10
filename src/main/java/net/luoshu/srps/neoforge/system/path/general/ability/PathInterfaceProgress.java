package net.luoshu.srps.neoforge.system.path.general.ability;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.Map;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.network.codec.StreamCodec;

// 独立保存各命途接口成长投入和已开放接口。
public record PathInterfaceProgress(Map<PathType,Entry> paths) {
    public record Entry(int purchased,int unlocked) {
        public static final Entry EMPTY=new Entry(0,0);
        public static final Codec<Entry> CODEC=RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0,5000).fieldOf("purchased").forGetter(Entry::purchased),
            Codec.intRange(0,5).fieldOf("unlocked").forGetter(Entry::unlocked)
        ).apply(instance,Entry::new));
        public Entry {
            if(purchased<0 || purchased>5000 || unlocked<0 || unlocked>5)throw new IllegalArgumentException("接口成长数据无效");
        }
    }
    public static final PathInterfaceProgress EMPTY=new PathInterfaceProgress(Map.of());
    public static final Codec<PathInterfaceProgress> CODEC=Codec.unboundedMap(PathType.CODEC,Entry.CODEC)
        .xmap(PathInterfaceProgress::new,PathInterfaceProgress::paths);
    public static final StreamCodec<ByteBuf,PathInterfaceProgress> STREAM_CODEC=net.minecraft.network.codec.ByteBufCodecs.fromCodec(CODEC);
    public PathInterfaceProgress {paths=Map.copyOf(paths);}
    public Entry entry(PathType path) {return paths.getOrDefault(path,Entry.EMPTY);}
    public PathInterfaceProgress with(PathType path,Entry entry) {
        var map=new java.util.LinkedHashMap<PathType,Entry>();map.putAll(paths);map.put(path,entry);return new PathInterfaceProgress(map);
    }
}
