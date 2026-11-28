package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.List;
import java.util.stream.Stream;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition;
import net.luoshu.srps.neoforge.system.path.general.PathType;

public final class PathNodeFlow {
    public List<PathDefinition.Parameter> parameters=List.of();
    private boolean eventTargetPossible;
    public PathNodeFlow() {}
    public PathNodeFlow(PathAbilityRule.Trigger<?> trigger,PathType path) {
        this(trigger.pathParameters(path));
        eventTargetPossible=trigger.provides(PathNodeType.ValueType.ENTITY);
    }
    static PathNodeFlow unknownSource() {
        var flow=new PathNodeFlow();
        flow.eventTargetPossible=true;
        return flow;
    }
    public boolean hasEntityInput() {return target!=null || eventTargetPossible;}
    public void captureTarget(PathAbilityDesign.Node node) {
        if(target==null)target=eventTargetPossible?node.kind():SrpsAbilityNodes.SELF;
    }
    public PathNodeFlow(List<PathDefinition.Parameter> parameters) {this.parameters=List.copyOf(parameters);}
    public void advance(PathAbilityDesign.Node node) {
        node.kind().definition().advance(node,this);
        parameters=Stream.concat(parameters.stream(),node.kind().definition().providedPathParameters(node).stream()).distinct().toList();
    }
    public boolean crystals,growth,value,direction,block,position,positionalDirection;
    public PathAbilityDesign.Kind target;
    public PathGraphNode.Requirement optionalInput(PathAbilityRule.Trigger<?> trigger,boolean enabled,PathNodeType.ValueType type) {
        return switch(type) {
            case ENTITY -> optionalInput("srps.parameter.entities",target!=null,trigger,enabled,type);
            case NUMBER -> optionalInput("srps.parameter.number",value,trigger,enabled,type);
            case VECTOR -> optionalInput("srps.parameter.direction",direction,trigger,enabled,type);
            case POSITION -> optionalInput("srps.parameter.position",position,trigger,enabled,type);
            case BLOCK -> optionalInput("srps.parameter.block",block,trigger,enabled,type);
            default -> throw new IllegalArgumentException(type.name());
        };
    }
    private static PathGraphNode.Requirement optionalInput(String label,boolean upstream,PathAbilityRule.Trigger<?> trigger,boolean enabled,PathNodeType.ValueType type) {
        boolean fromTrigger=enabled && !upstream && trigger.provides(type);
        return new PathGraphNode.Requirement(label,enabled && upstream || fromTrigger,true,fromTrigger?type:null);
    }
    public int stores;
    public PathNodeFlow copy() {
        var copy=new PathNodeFlow(parameters);copy.eventTargetPossible=eventTargetPossible;copy.crystals=crystals;copy.growth=growth;copy.value=value;copy.direction=direction;copy.block=block;copy.position=position;copy.positionalDirection=positionalDirection;copy.target=target;copy.stores=stores;return copy;
    }
}
