package net.luoshu.srps.neoforge.system.path.general.ability;

import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.*;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;
import java.util.function.*;
import net.minecraft.resources.ResourceLocation;

public record PathAbilityRule(Trigger.Instance<?> source,List<Condition> modifiers) {
    public static final class Trigger<P> implements StringRepresentable {
        public record Group(String id,String label) {}
        public record Instance<P>(Trigger<P> type,P parameters) {
            public Instance {type.parametersCodec.encodeStart(JsonOps.INSTANCE,parameters).getOrThrow(IllegalArgumentException::new);}
            public void validateAvailable(PathType path) {
                if(!type.available(path) || !type.allowed.test(parameters))throw Texts.error("srps.path_ability_rule.text_6");
            }
            public boolean allowed() {return type.allowed.test(parameters);}
            public boolean accepts(double value) {return type.accepts.test(parameters,value);}
        }
        public static final ContentRegistry<Trigger<?>> REGISTRY=new ContentRegistry<>(Trigger::getSerializedName);
        public static final Codec<Trigger<?>> CODEC=REGISTRY.codec();
        public static final MapCodec<Instance<?>> INSTANCE_CODEC=CODEC.dispatchMap("trigger",Instance::type,Trigger::instanceCodec);
        public record Parameter(String id,String label,PathNodeType.ValueType type) {
            public static final Parameter IMAGINARY_ENERGY=new Parameter("event_value","srps.parameter.energy",PathNodeType.ValueType.NUMBER);
            public Parameter {new PathNodeType.Port(id,type,false);Objects.requireNonNull(label);}
        }
        private final String id,name,summary;
        private final Group group;
        private final List<Parameter> outputs;
        private final List<Component> details;
        private final PathType owner;
        private final Codec<P> parametersCodec;
        private final MapCodec<P> fields;
        private final P defaults;
        private final Predicate<P> allowed;
        private final BiPredicate<P,Double> accepts;
        public enum Origin { EVENT, IMAGINARY_ENERGY }
        private final Origin origin;
        public boolean imaginaryEnergy() {return origin==Origin.IMAGINARY_ENERGY;}
        private final boolean sourceCooldown;
        public Trigger(String id,String name,PathType owner,List<Parameter> outputs,String summary,List<Component> details,
            Codec<P> codec,P defaults,Predicate<P> allowed,BiPredicate<P,Double> accepts) {
            this(id,name,owner,outputs,summary,details,codec.optionalFieldOf("parameters",defaults),defaults,allowed,accepts);
        }
        public Trigger(String id,String name,PathType owner,List<Parameter> outputs,String summary,List<Component> details,
            MapCodec<P> fields,P defaults,Predicate<P> allowed,BiPredicate<P,Double> accepts) {
            this(id,name,owner,outputs,summary,details,fields,defaults,allowed,accepts,new Group(id,name));
        }
        public Trigger(String id,String name,PathType owner,List<Parameter> outputs,String summary,List<Component> details,
            MapCodec<P> fields,P defaults,Predicate<P> allowed,BiPredicate<P,Double> accepts,Group group) {
            this(id,name,owner,outputs,summary,details,fields,defaults,allowed,accepts,group,true);
        }
        public Trigger(String id,String name,PathType owner,List<Parameter> outputs,String summary,List<Component> details,
            MapCodec<P> fields,P defaults,Predicate<P> allowed,BiPredicate<P,Double> accepts,Group group,boolean sourceCooldown) {
            this(id,name,owner,outputs,summary,details,fields,defaults,allowed,accepts,group,sourceCooldown,Origin.EVENT);
        }
        public Trigger(String id,String name,PathType owner,List<Parameter> outputs,String summary,List<Component> details,
            MapCodec<P> fields,P defaults,Predicate<P> allowed,BiPredicate<P,Double> accepts,Group group,boolean sourceCooldown,Origin origin) {
            this.origin=Objects.requireNonNull(origin);
            this.group=Objects.requireNonNull(group);
            this.sourceCooldown=sourceCooldown;
            this.id=Objects.requireNonNull(id);this.name=Objects.requireNonNull(name);this.owner=owner;this.outputs=List.copyOf(outputs);this.summary=Objects.requireNonNull(summary);this.details=List.copyOf(details);
            if(outputs.stream().map(Parameter::id).distinct().count()!=outputs.size())throw Texts.error("srps.path_ability_rule.text_5");
            this.fields=Objects.requireNonNull(fields);this.parametersCodec=fields.codec();this.defaults=Objects.requireNonNull(defaults);
            this.allowed=Objects.requireNonNull(allowed);this.accepts=Objects.requireNonNull(accepts);
            instantiate();
        }
        public static <P> Trigger<P> register(Trigger<P> type) {REGISTRY.register(type);return type;}
        public static List<Trigger<?>> availableTypes() {return REGISTRY.values().stream().filter(t -> !t.id.equals("none")).toList();}
        public Instance<P> instantiate() {return new Instance<>(this,defaults);}
        public Instance<P> instantiate(P parameters) {return new Instance<>(this,parameters);}
        private MapCodec<Instance<P>> instanceCodec() {
            return fields.xmap(this::instantiate,Instance::parameters);
        }
        @Override public String getSerializedName() {return id;}
        public String elementId() {return ContentRegistry.elementId(id);}
        public String displayName() {return name;}
        public Group group() {return group;}
        public List<Trigger<?>> groupChoices() {return availableTypes().stream().filter(t -> t.group.equals(group)).toList();}
        public PathType exclusivePath() {return owner;}
        public ResourceLocation icon() {
            var location=ResourceLocation.parse(group.id().contains(":")?group.id():"srps:"+group.id());
            return location.withPath("textures/ui/ability_rules/"+location.getPath()+".png");
        }
        public String summary() {return summary;}
        public List<Component> details() {return details;}
        public List<Parameter> outputs() {return outputs;}
        public boolean sourceCooldown() {return sourceCooldown;}
        public List<PathDefinition.Parameter> pathParameters(PathType path) {
            return path!=null && available(path)?path.definition().parameters():List.of();
        }
        private String label(String id,String fallback) {return outputs.stream().filter(p -> p.id().equals(id)).map(Parameter::label).findFirst().orElse(fallback);}
        public String valueLabel() {return label("event_value","srps.parameter.event_value");}
        public String entityLabel() {return label("event_entity","srps.parameter.event_entity");}
        public boolean hasEventValue() {return outputs.stream().anyMatch(p -> p.id().equals("event_value"));}
        public boolean hasEventEntity() {return outputs.stream().anyMatch(p -> p.id().equals("event_entity"));}
        public boolean provides(PathNodeType.ValueType type) {return outputs.stream().anyMatch(p -> p.type()==type);}
        public boolean hasPosition() {return provides(PathNodeType.ValueType.POSITION);}
        public static Trigger<?>[] values() {return REGISTRY.values().toArray(Trigger<?>[]::new);}
        public boolean available(PathType path) {return !id.equals("none") && (owner==null || owner==path || path!=null && path.definition().abilityAccess().allTriggers());}
        public int ordinal() {return REGISTRY.values().indexOf(this);}
    }
    public enum ChangeDirection implements StringRepresentable {
        POSITIVE("positive",1),NEGATIVE("negative",-1);
        private final String id;
        private final int sign;
        ChangeDirection(String id,int sign) {this.id=id;this.sign=sign;}
        @Override public String getSerializedName() {return id;}
        public boolean matches(double delta) {return Double.isFinite(delta) && delta*sign>0;}
        public static final Codec<ChangeDirection> CODEC=StringRepresentable.fromEnum(ChangeDirection::values);
    }
    public PathAbilityRule(Trigger<?> trigger,List<Condition> modifiers) {this(trigger.instantiate(),modifiers);}
    public Trigger<?> trigger() {return source.type();}
    public record Condition(PathAbilityDesign.Kind kind,PathNodeType.Instance<?> configuration) {
        public static List<PathAbilityDesign.Kind> availableTypes() {return PathAbilityDesign.Kind.availableTypes().stream().filter(PathAbilityDesign.Kind::judgment).toList();}
        public static final Codec<Condition> CODEC=PathAbilityDesign.Kind.CODEC.validate(kind -> kind.judgment()?DataResult.success(kind)
            :DataResult.error(() -> "srps.path_ability_rule.text_4")).dispatch("kind",Condition::kind,kind -> codec(kind,kind.definition()));
        private static <P> MapCodec<Condition> codec(PathAbilityDesign.Kind kind,PathGraphNode<P> definition) {
            return definition.parametersCodec().xmap(parameters -> new Condition(kind,parameters),condition -> definition.type().instantiate(definition.parameters(condition.node())));
        }
        public Condition {
            Objects.requireNonNull(kind);
            if(!kind.judgment())throw Texts.error("srps.path_ability_rule.text_4");
            new PathAbilityDesign.Node("condition",kind,0,0,configuration);
        }
        public Condition(PathAbilityDesign.Kind kind,int preset) {this(kind,kind.definition().numericConfiguration(preset,null));}
        public Condition(PathAbilityDesign.Kind kind) {this(kind,kind.definition().defaults());}
        public Condition(PathAbilityDesign.Node node) {this(node.kind(),node.configuration());}
        public int preset() {return node().preset();}
        public PathAbilityDesign.Node node() {return new PathAbilityDesign.Node("condition",kind,0,0,configuration);}
        public String displayName() {return node().label();}
        public boolean matches(boolean state) {return preset()==0?state:!state;}
        public boolean matches(Player player) {return kind.definition().matches(player,node());}
        public boolean matches(Player player,List<PathDefinition.Parameter> parameters) {
            return kind.definition().matches(player,PathDefinition.Parameter.forExecution(node(),player,parameters),parameters);
        }
    }
    public static final PathAbilityRule DEFAULT=new PathAbilityRule(SrpsTriggers.NONE,List.of());
    public static final Codec<PathAbilityRule> CODEC=RecordCodecBuilder.create(i -> i.group(
        Trigger.INSTANCE_CODEC.forGetter(PathAbilityRule::source),
        Condition.CODEC.sizeLimitedListOf(3).fieldOf("modifiers").forGetter(PathAbilityRule::modifiers)
    ).apply(i,PathAbilityRule::new));
    public PathAbilityRule {
        Objects.requireNonNull(source);modifiers=List.copyOf(modifiers);
        if(modifiers.size()>3 || modifiers.stream().map(Condition::kind).distinct().count()!=modifiers.size())
            throw Texts.error("srps.path_ability_rule.text_3");
        if(source.type()==SrpsTriggers.NONE && !modifiers.isEmpty())throw Texts.error("srps.path_ability_circuits.text_5");
    }
    public boolean matches(Player player) {return modifiers.stream().allMatch(m -> m.matches(player));}
    public boolean matches(Player player,PathType path) {
        var parameters=trigger().pathParameters(path);
        return modifiers.stream().allMatch(m -> m.matches(player,parameters));
    }
    public PathAbilityRule withCondition(Condition condition) {
        var next=new ArrayList<>(modifiers);
        for(int i=0;i<next.size();i++)if(next.get(i).kind()==condition.kind()) {
            next.set(i,condition);return new PathAbilityRule(source,next);
        }
        next.add(condition);return new PathAbilityRule(source,next);
    }
    public void validateAvailable(PathType path) {
        validateAvailable();
        if(trigger()!=SrpsTriggers.NONE)source.validateAvailable(path);
        modifiers.forEach(condition -> {
            condition.configuration().validateAvailable(path);
            condition.kind().definition().validateOrigin(trigger());
            condition.kind().definition().validateParameters(condition.node(),trigger().pathParameters(path));
        });
    }
    public void validateAvailable() {
        if(!source.allowed() || trigger()!=SrpsTriggers.NONE && !Trigger.availableTypes().contains(trigger()) || modifiers.stream().anyMatch(c -> !Condition.availableTypes().contains(c.kind())))
            throw Texts.error("srps.path_ability_rule.text_2");
    }
    public String summary() {
        return Texts.format("srps.path_ability_rule.format_1", trigger().displayName(), (modifiers.isEmpty()?"srps.path_ability_rule.text_1":" → "+Texts.join(" + ",modifiers.stream().map(Condition::displayName).toList())));
    }
}
