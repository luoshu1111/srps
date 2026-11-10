package net.luoshu.srps.neoforge.path.general.ability;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

// 按稳定标识注册节点类型，并在装配完成后冻结编解码目录。
public final class PathNodeRegistry {
    private final Map<ResourceLocation,PathNodeType<?>> types=new LinkedHashMap<>();
    private Codec<PathNodeType.Instance<?>> codec;

    public <P> PathNodeType<P> register(PathNodeType<P> type) {
        Objects.requireNonNull(type);
        if(codec!=null)throw new IllegalStateException("Node registry is frozen");
        if(types.putIfAbsent(type.id(),type)!=null)throw new IllegalArgumentException("Duplicate node type: "+type.id());
        return type;
    }
    public PathNodeRegistry freeze() {
        if(codec==null) {
            Codec<PathNodeType<?>> typeCodec=ResourceLocation.CODEC.flatXmap(id -> {
                var type=types.get(id);
                return type==null?DataResult.error(() -> "Unknown node type: "+id):DataResult.success(type);
            },type -> types.get(type.id())==type?DataResult.success(type.id()):DataResult.error(() -> "Unregistered node type: "+type.id()));
            codec=typeCodec.dispatch("type",PathNodeType.Instance::type,PathNodeType::instanceCodec);
        }
        return this;
    }
    public PathNodeType<?> require(ResourceLocation id) {
        var type=types.get(id);
        if(type==null)throw new IllegalArgumentException("Unknown node type: "+id);
        return type;
    }
    public List<PathNodeType<?>> types() {return List.copyOf(types.values());}
    public Codec<PathNodeType.Instance<?>> codec() {
        if(codec==null)throw new IllegalStateException("Freeze node registry before encoding");
        return codec;
    }
}
