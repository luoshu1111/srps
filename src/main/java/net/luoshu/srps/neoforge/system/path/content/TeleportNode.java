package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.network.chat.Component;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.luoshu.srps.neoforge.system.path.trailblaze.TeleportAnchors;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.UUIDUtil;

public final class TeleportNode extends PathGraphNode<TeleportNode.Destination> {
    private static final List<Component> DETAILS = NodeExamples.details("srps.node.teleport.usage", Texts.component("srps.node.teleport.example",
        NodeExamples.chain(
            Texts.component("srps.srps_triggers.text_18"),
            Texts.component("srps.srps_triggers.text_14"),
            NodeExamples.setting("srps.node.teleport.name", "srps.node.teleport.anchor"))));

    public record Destination(Optional<UUID> waystone, Optional<UUID> anchor) {
        static final Destination INPUT = new Destination(Optional.empty(), Optional.empty());
        public static Destination waystone(UUID id) { return new Destination(Optional.of(id), Optional.empty()); }
        public static Destination anchor(UUID id) { return new Destination(Optional.empty(), Optional.of(id)); }
    }

    private static final MapCodec<Destination> FIELDS = RecordCodecBuilder.<Destination>mapCodec(i -> i.group(
        UUIDUtil.CODEC.optionalFieldOf("waystone").forGetter(Destination::waystone),
        UUIDUtil.CODEC.optionalFieldOf("anchor").forGetter(Destination::anchor)
    ).apply(i, Destination::new)).validate(d -> d.anchor().isPresent() && d.waystone().isPresent()
        ? DataResult.error(() -> "srps.node.teleport.conflicting_destinations") : DataResult.success(d));
    public TeleportNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:teleport"),PathNodeType.Role.RESULT,FIELDS.codec(),Destination.INPUT,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,true),new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,true)),
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false)),SrpsPaths.TRAILBLAZE),FIELDS,
            "srps.node.teleport.name","srps.node.teleport.description",Category.ACTION, DETAILS);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        flow.captureTarget(node);
        flow.position=true;
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var mode = parameters(node);
        var player = context.player();
        var destination = input.position();
        if (mode.anchor().isPresent()) destination = TeleportAnchors.resolve(player,mode.anchor().get());
        else if (mode.waystone().isPresent()) destination = WaystoneDestinations.resolve(player,mode.waystone().get());
        if (!mode.equals(Destination.INPUT) && destination == null) return null;
        return TeleportEntities.apply(player,input.withTargets(context.optionalTargets(input,player)),destination,mode.waystone().isPresent());
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),flow.optionalInput(trigger,connected,PathNodeType.ValueType.ENTITY),
            flow.optionalInput(trigger,connected && parameters(node).equals(Destination.INPUT),PathNodeType.ValueType.POSITION));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.position");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities") || parameter.equals("srps.parameter.position") && parameters(node).equals(Destination.INPUT);}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.position");}
    @Override public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {return Set.of(SrpsPaths.TRAILBLAZE);}
    @Override public PathAbilityDesign.Kind initialTarget() {return SrpsAbilityNodes.SELF;}
    @Override public int defaultCost() {return 4;}
    @Override public String parameterText(PathAbilityDesign.Node node) {
        if (parameters(node).anchor().isPresent()) return "srps.node.teleport.anchor";
        return parameters(node).equals(Destination.INPUT)?"srps.node.teleport.input_position":"srps.node.teleport.waystone";}
    @Override public List<Control> controls(PathAbilityDesign.Node node,Player player) {
        var options=new ArrayList<ChoiceEntry>();
        options.add(new Option("teleport-input","srps.node.teleport.input_position",n -> parameters(n).equals(Destination.INPUT),n -> configure(n,Destination.INPUT)));
        options.add(new ItemBinding("teleport-anchor-"+node.id(),net.luoshu.srps.neoforge.i18n.Texts.component("srps.node.teleport.anchor"),
            n -> parameters(n).anchor(),(n,id) -> configure(n,Destination.anchor(id))));
        var available=WaystoneDestinations.available(player);
        if(parameters(node).waystone().isPresent() && available.stream().noneMatch(destination -> parameters(node).waystone().get().equals(destination.id())))
            options.add(new Option("teleport-unavailable","srps.node.teleport.unavailable",n -> parameters(n).equals(parameters(node)),n -> configure(n,parameters(node))));
        for(var destination:available)options.add(new Option("teleport-"+destination.id(),destination.name(),
            n -> parameters(n).waystone().equals(Optional.of(destination.id())),n -> configure(n,Destination.waystone(destination.id()))));
        return List.of(new Choice(options));
    }
}
