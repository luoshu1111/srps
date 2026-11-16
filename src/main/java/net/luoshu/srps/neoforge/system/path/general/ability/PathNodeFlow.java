package net.luoshu.srps.neoforge.system.path.general.ability;

public final class PathNodeFlow {
    public java.util.List<net.luoshu.srps.neoforge.system.path.general.PathDefinition.Parameter> parameters=java.util.List.of();
    public PathNodeFlow() {}
    public PathNodeFlow(java.util.List<net.luoshu.srps.neoforge.system.path.general.PathDefinition.Parameter> parameters) {this.parameters=java.util.List.copyOf(parameters);}
    public void advance(PathAbilityDesign.Node node) {
        node.kind().definition().advance(node,this);
        parameters=java.util.stream.Stream.concat(parameters.stream(),node.kind().definition().providedPathParameters(node).stream()).distinct().toList();
    }
    public boolean crystals,growth,value,direction,block,position,positionalDirection;
    public PathAbilityDesign.Kind target;
    public int stores;
    public PathNodeFlow copy() {
        var copy=new PathNodeFlow(parameters);copy.crystals=crystals;copy.growth=growth;copy.value=value;copy.direction=direction;copy.block=block;copy.position=position;copy.positionalDirection=positionalDirection;copy.target=target;copy.stores=stores;return copy;
    }
}
