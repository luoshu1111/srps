package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

public final class TeleportNode extends PathGraphNode<Optional<UUID>> {
    private static final MapCodec<Optional<UUID>> FIELDS=net.minecraft.core.UUIDUtil.CODEC.optionalFieldOf("waystone");
    public TeleportNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:teleport"),PathNodeType.Role.RESULT,FIELDS.codec(),Optional.empty(),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,true),new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,true)),
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false)),SrpsPaths.TRAILBLAZE),FIELDS,
            "srps.node.teleport.name","srps.node.teleport.description",Category.ACTION);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.position=true;}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var stone=parameters(node);
        var destination=stone.isPresent()?WaystoneDestinations.resolve(context.player(),stone.get()):input.position();
        if(stone.isPresent() && destination==null)return null;
        return TeleportEntities.apply(context.player(),input,destination);
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.entities",flow.target!=null,true),
            new Requirement("srps.parameter.position",parameters(node).isEmpty() && (flow.position || trigger.hasPosition()),true));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.position");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities") || parameter.equals("srps.parameter.position") && parameters(node).isEmpty();}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.position");}
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {return parameters(node).isEmpty() && !flow.position && parameter.id().equals("position");}
    @Override public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {return Set.of(SrpsPaths.TRAILBLAZE);}
    @Override public PathAbilityDesign.Kind initialTarget() {return net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.SELF;}
    @Override public int defaultCost() {return 4;}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("srps.node.teleport.usage","srps.node.teleport.example");}
    @Override public String parameterText(PathAbilityDesign.Node node) {return parameters(node).isEmpty()?"srps.node.teleport.input_position":"srps.node.teleport.waystone";}
    @Override public List<Control> controls(PathAbilityDesign.Node node,Player player) {
        var options=new ArrayList<Option>();
        options.add(new Option("teleport-input","srps.node.teleport.input_position",n -> parameters(n).isEmpty(),n -> configure(n,Optional.empty())));
        var available=WaystoneDestinations.available(player);
        if(parameters(node).isPresent() && available.stream().noneMatch(destination -> parameters(node).get().equals(destination.id())))
            options.add(new Option("teleport-unavailable","srps.node.teleport.unavailable",n -> parameters(n).equals(parameters(node)),n -> configure(n,parameters(node))));
        for(var destination:available)options.add(new Option("teleport-"+destination.id(),destination.name(),
            n -> parameters(n).equals(Optional.of(destination.id())),n -> configure(n,Optional.of(destination.id()))));
        return List.of(new Choice(options));
    }
}
