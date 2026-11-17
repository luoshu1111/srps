package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.List;
import java.util.stream.Stream;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition;

public final class PathNodeFlow {
    public List<PathDefinition.Parameter> parameters=List.of();
    public PathNodeFlow() {}
    public PathNodeFlow(List<PathDefinition.Parameter> parameters) {this.parameters=List.copyOf(parameters);}
    public void advance(PathAbilityDesign.Node node) {
        node.kind().definition().advance(node,this);
        parameters=Stream.concat(parameters.stream(),node.kind().definition().providedPathParameters(node).stream()).distinct().toList();
    }
    public boolean crystals,growth,value,direction,block,position,positionalDirection;
    public PathAbilityDesign.Kind target;
    public int stores;
    public PathNodeFlow copy() {
        var copy=new PathNodeFlow(parameters);copy.crystals=crystals;copy.growth=growth;copy.value=value;copy.direction=direction;copy.block=block;copy.position=position;copy.positionalDirection=positionalDirection;copy.target=target;copy.stores=stores;return copy;
    }
}
