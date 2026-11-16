package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.resources.ResourceLocation;

public final class PathNodeType<P> {
    public enum Role { TRIGGER, REGISTRAR, MODIFIER, RESULT }
    public enum ValueType { FLOW, BOOLEAN, NUMBER, ENTITY, ENTITIES, VECTOR, BLOCK, POSITION, CRYSTALS, GROWTH, PATH_PARAMETER }

    public record Port(String name,ValueType type,boolean optional) {
        public Port {
            if(name==null || !name.matches("[a-z][a-z0-9_]{0,47}"))throw Texts.error("srps.path_node_type.text_2");
            Objects.requireNonNull(type);
        }
    }

    public record Instance<P>(PathNodeType<P> type,P parameters) {
        public PathType exclusivePath() {return type.exclusivePath();}
        public boolean available(PathType path) {return exclusivePath()==null || path!=null && path.acceptsNodesFrom(exclusivePath());}
        public void validateAvailable(PathType path) {
            var owner=exclusivePath();
            if(!available(path))throw Texts.error("srps.ability_node_tooltip.text_6", owner.displayName());
        }
        public Instance {
            Objects.requireNonNull(type);Objects.requireNonNull(parameters);
            type.parametersCodec.encodeStart(JsonOps.INSTANCE,parameters).getOrThrow(IllegalArgumentException::new);
        }
    }

    private final ResourceLocation id;
    private final PathType exclusivePath;
    private final Role role;
    private final Codec<P> parametersCodec;
    private final P defaults;
    private final List<Port> inputs,outputs;

    public PathNodeType(ResourceLocation id,Role role,Codec<P> parametersCodec,P defaults,List<Port> inputs,List<Port> outputs) {
        this(id,role,parametersCodec,defaults,inputs,outputs,null);
    }

    public PathNodeType(ResourceLocation id,Role role,Codec<P> parametersCodec,P defaults,List<Port> inputs,List<Port> outputs,PathType exclusivePath) {
        this.exclusivePath=exclusivePath;
        this.id=Objects.requireNonNull(id);
        this.role=Objects.requireNonNull(role);
        this.parametersCodec=Objects.requireNonNull(parametersCodec);
        this.defaults=Objects.requireNonNull(defaults);
        this.inputs=ports(inputs);this.outputs=ports(outputs);
        parametersCodec.encodeStart(JsonOps.INSTANCE,defaults).getOrThrow(IllegalArgumentException::new);
    }

    private static List<Port> ports(List<Port> ports) {
        var copy=List.copyOf(ports);var names=new HashSet<String>();
        for(var port:copy)if(!names.add(port.name()))throw Texts.error("srps.path_node_type.text_1", port.name());
        return copy;
    }

    public ResourceLocation id() {return id;}
    public PathType exclusivePath() {return exclusivePath;}
    public Role role() {return role;}
    public Codec<P> parametersCodec() {return parametersCodec;}
    public P defaults() {return defaults;}
    public List<Port> inputs() {return inputs;}
    public List<Port> outputs() {return outputs;}
    public Instance<P> instantiate() {return instantiate(defaults);}
    public Instance<P> instantiate(P parameters) {return new Instance<>(this,parameters);}
    public boolean accepts(String input,PathNodeType<?> source,String output) {
        var destination=inputs.stream().filter(port -> port.name().equals(input)).findFirst();
        var origin=source.outputs.stream().filter(port -> port.name().equals(output)).findFirst();
        return destination.isPresent() && origin.isPresent() && destination.get().type()==origin.get().type();
    }
    MapCodec<Instance<P>> instanceCodec() {
        return parametersCodec.optionalFieldOf("parameters",defaults).xmap(this::instantiate,Instance::parameters);
    }
}
