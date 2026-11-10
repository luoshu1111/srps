package net.luoshu.srps.neoforge.system.path.general.ability;

import com.mojang.serialization.Codec;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.ContentRegistry;
import net.minecraft.resources.ResourceLocation;

// 按稳定标识注册节点类型，并在装配完成后冻结编解码目录。
public final class PathNodeRegistry {
    private final ContentRegistry<PathNodeType<?>> types=new ContentRegistry<>(type -> type.id().toString());
    private final Codec<PathNodeType.Instance<?>> codec=types
        .codec(ResourceLocation.CODEC.xmap(ResourceLocation::toString,ResourceLocation::parse))
        .dispatch("type",PathNodeType.Instance::type,PathNodeType::instanceCodec);

    public <P> PathNodeType<P> register(PathNodeType<P> type) {
        types.register(type);
        return type;
    }
    void checkRegistration(PathNodeType<?> type) {
        types.checkRegistration(type);
    }
    public PathNodeRegistry freeze() {
        types.freeze();
        return this;
    }
    public Codec<PathNodeType.Instance<?>> codec() {
        return codec;
    }
    public PathNodeType<?> require(ResourceLocation id) {
        return types.require(id.toString());
    }
    public List<PathNodeType<?>> types() {return types.values();}
}
