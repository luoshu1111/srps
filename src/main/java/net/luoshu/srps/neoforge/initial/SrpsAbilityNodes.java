package net.luoshu.srps.neoforge.initial;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.path.general.ability.PathNodeRegistry;
import net.luoshu.srps.neoforge.path.general.ability.PathNodeType;
import net.minecraft.resources.ResourceLocation;

// 装配当前节点类型及其参数契约。
public final class SrpsAbilityNodes {
    public record Settings(int preset,java.util.Optional<PathAbilityDesign.RangeSettings> range) {
        public Settings(int preset) {this(preset,java.util.Optional.empty());}
        private static final Settings DEFAULT=new Settings(0);
        private static final Codec<Settings> CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0,2000).fieldOf("preset").forGetter(Settings::preset),
            PathAbilityDesign.RangeSettings.CODEC.optionalFieldOf("range").forGetter(Settings::range)
        ).apply(i,Settings::new));
        public PathAbilityDesign.Node node(String id,PathAbilityDesign.Kind kind,int x,int y) {
            return new PathAbilityDesign.Node(id,kind,x,y,preset,range.orElse(null));
        }
    }

    private static final Map<PathAbilityDesign.Kind,Function<Settings,PathType>> EXCLUSIVE_PATHS=Map.of(
        PathAbilityDesign.Kind.SUPPORT,settings -> PathType.TRAILBLAZE,
        PathAbilityDesign.Kind.MOTION,settings -> settings.preset()%2==0?PathType.TRAILBLAZE:null);
    private static final Map<PathAbilityDesign.Kind,PathNodeType<Settings>> GRAPH_TYPES=new EnumMap<>(PathAbilityDesign.Kind.class);
    public static final PathNodeRegistry REGISTRY=create();

    private SrpsAbilityNodes() {}

    private static PathNodeRegistry create() {
        var registry=new PathNodeRegistry();
        for(var kind:PathAbilityDesign.Kind.AVAILABLE) {
            var codec=Settings.CODEC.validate(settings -> {
                try {settings.node("validation",kind,0,0);return DataResult.success(settings);}
                catch(IllegalArgumentException error) {return DataResult.error(error::getMessage);}
            });
            var type=new PathNodeType<>(ResourceLocation.fromNamespaceAndPath("srps",kind.getSerializedName()),role(kind),codec,Settings.DEFAULT,
                List.of(new PathNodeType.Port("in",PathNodeType.ValueType.FLOW,false)),
                List.of(new PathNodeType.Port("next",PathNodeType.ValueType.FLOW,false)),EXCLUSIVE_PATHS.getOrDefault(kind,settings -> null));
            GRAPH_TYPES.put(kind,registry.register(type));
        }
        return registry.freeze();
    }

    private static PathNodeType.Role role(PathAbilityDesign.Kind kind) {
        return switch(kind) {
            case HEAL,HARM,MOTION,SUPPORT -> PathNodeType.Role.RESULT;
            case EVENT_VALUE,SELF,OTHER,READ,CONSTANT,RANGE -> PathNodeType.Role.REGISTRAR;
            case COUNT,RATIO,STORE,DIRECTION,FILTER,SNEAKING,SPRINTING,JUMPING -> PathNodeType.Role.MODIFIER;
            default -> throw new IllegalArgumentException("Node has no runtime contract: "+kind);
        };
    }

    public static PathNodeType<Settings> type(PathAbilityDesign.Kind kind) {
        var type=GRAPH_TYPES.get(kind);
        if(type==null)throw new IllegalArgumentException("Node kind is not enabled: "+kind);
        return type;
    }
    public static PathType exclusivePath(PathAbilityDesign.Node node) {return type(node.kind()).exclusivePath(settings(node));}
    public static PathNodeType.Instance<Settings> adapt(PathAbilityDesign.Node node) {
        return type(node.kind()).instantiate(settings(node));
    }
    private static Settings settings(PathAbilityDesign.Node node) {
        return new Settings(node.preset(),node.kind()==PathAbilityDesign.Kind.RANGE?java.util.Optional.of(node.range()):java.util.Optional.empty());
    }
    public static PathAbilityDesign.Node restore(PathNodeType.Instance<?> instance,String id,int x,int y) {
        for(var entry:GRAPH_TYPES.entrySet())if(entry.getValue()==instance.type() && instance.parameters() instanceof Settings settings)
            return settings.node(id,entry.getKey(),x,y);
        throw new IllegalArgumentException("Node type has no graph representation: "+instance.type().id());
    }
}
